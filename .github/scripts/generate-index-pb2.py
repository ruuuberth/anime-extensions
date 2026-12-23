#!/usr/bin/env python3

import argparse
import difflib
import hashlib
import os
import platform
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path

assert sys.version_info >= (3, 12), "Requires Python 3.12+"

PROTO_COMMIT = "38cb753"
PROTO_URL = f"https://raw.githubusercontent.com/aniyomiorg/extensions-lib/{PROTO_COMMIT}/index/index.proto"
PROTO_SOURCE_URL = f"https://github.com/aniyomiorg/extensions-lib/blob/{PROTO_COMMIT}/index/index.proto"
PROTO_SHA256 = "891ffb433af5d7dc449d1e38638fc4457609614b029aebdf4ad4f2befd719608"
PROTOC_VERSION = "35.1"
PROTOBUF_PYTHON_VERSION = "7.35.1"
PROTOC_SHA256 = {
    "linux-x86_64": "6930ebf62bd4ea607b98fff052596c6ee564b9835b4ce172c75a3f53ae9d91b7",
    "linux-aarch_64": "01bf9d08808c7f96678b63f4bd8efa559bb4f83d5a7a270d5edaf507f9d5d9cf",
    "osx-x86_64": "537d73604a344ded6fc94e98e07e529d4fe3e4a0b09e59905353950fafc2a1f7",
    "osx-aarch_64": "193289af0470c6a1aada357d4fba0bbf8d78bfaac8b5e42ca30af2ef75583de2",
}
SOURCE_HEADER = re.compile(r"^# source: .*$", re.MULTILINE)
RUNTIME_HEADER = re.compile(r"^# Protobuf Python Version: .*$", re.MULTILINE)


def protoc_platform(system: str | None = None, machine: str | None = None) -> str:
    system_name = (system or platform.system()).lower()
    machine_name = (machine or platform.machine()).lower()
    if system_name == "linux":
        if machine_name in ("x86_64", "amd64"):
            return "linux-x86_64"
        if machine_name in ("aarch64", "arm64"):
            return "linux-aarch_64"
    elif system_name == "darwin":
        if machine_name in ("x86_64", "amd64"):
            return "osx-x86_64"
        if machine_name == "arm64":
            return "osx-aarch_64"
    raise ValueError(f"Unsupported platform for protoc {PROTOC_VERSION}: {system_name}/{machine_name}")


def cache_dir() -> Path:
    base = os.environ.get("XDG_CACHE_HOME")
    root = Path(base) if base else Path.home() / ".cache"
    return root / "generate-index-pb2"


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download_verified(url: str, expected_sha256: str, destination: Path) -> Path:
    if destination.is_file() and sha256_file(destination) == expected_sha256:
        return destination
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_name(f"{destination.name}.tmp")
    try:
        with urllib.request.urlopen(url, timeout=120) as response, temporary.open("wb") as output:
            shutil.copyfileobj(response, output)
        actual = sha256_file(temporary)
        if actual != expected_sha256:
            raise RuntimeError(
                f"SHA-256 mismatch for {url}: expected {expected_sha256}, got {actual}"
            )
        temporary.replace(destination)
    finally:
        temporary.unlink(missing_ok=True)
    return destination


def normalize_python_binding(text: str, source_url: str) -> str:
    if not SOURCE_HEADER.search(text):
        raise ValueError("protoc output has no '# source:' header")
    normalized = SOURCE_HEADER.sub(f"# source: {source_url}", text, count=1)
    runtime = RUNTIME_HEADER.search(normalized)
    expected_runtime = f"# Protobuf Python Version: {PROTOBUF_PYTHON_VERSION}"
    if runtime is None or runtime.group(0).strip() != expected_runtime:
        actual = runtime.group(0).strip() if runtime else "missing"
        raise ValueError(
            f"Unexpected protobuf Python runtime header: {actual!r}, expected {expected_runtime!r}"
        )
    return normalized


def run_protoc(protoc: Path, proto_file: Path, output_dir: Path) -> None:
    subprocess.run(
        [
            str(protoc),
            f"--proto_path={proto_file.parent}",
            f"--python_out={output_dir}",
            f"--pyi_out={output_dir}",
            proto_file.name,
        ],
        cwd=proto_file.parent,
        check=True,
    )


def build_bindings(protoc: Path, proto_file: Path, output_dir: Path) -> dict[str, bytes]:
    run_protoc(protoc, proto_file, output_dir)
    python_text = (output_dir / "index_pb2.py").read_bytes().decode("utf-8")
    normalized = normalize_python_binding(python_text, PROTO_SOURCE_URL)
    return {
        "index_pb2.py": normalized.encode("utf-8"),
        "index_pb2.pyi": (output_dir / "index_pb2.pyi").read_bytes(),
    }


def write_or_check_bindings(
    generated: dict[str, bytes], target_dir: Path, check: bool
) -> int:
    if not check:
        for name, content in generated.items():
            target = target_dir / name
            target.write_bytes(content)
            print(f"Wrote {target}")
        return 0
    status = 0
    for name, content in generated.items():
        target = target_dir / name
        existing = target.read_bytes() if target.is_file() else b""
        if existing == content:
            continue
        status = 1
        diff = difflib.unified_diff(
            existing.decode("utf-8", errors="replace").splitlines(keepends=True),
            content.decode("utf-8", errors="replace").splitlines(keepends=True),
            fromfile=str(target),
            tofile=f"generated/{name}",
        )
        sys.stdout.writelines(diff)
    return status


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Regenerate index_pb2.py and index_pb2.pyi")
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args(argv)

    platform_key = protoc_platform()
    protoc_archive_name = f"protoc-{PROTOC_VERSION}-{platform_key}.zip"
    protoc_url = (
        f"https://github.com/protocolbuffers/protobuf/releases/download/"
        f"v{PROTOC_VERSION}/{protoc_archive_name}"
    )
    scripts_dir = Path(__file__).resolve().parent

    with tempfile.TemporaryDirectory() as temporary_name:
        temporary = Path(temporary_name)
        proto_file = download_verified(PROTO_URL, PROTO_SHA256, temporary / "index.proto")
        protoc_archive = download_verified(
            protoc_url,
            PROTOC_SHA256[platform_key],
            cache_dir() / protoc_archive_name,
        )
        protoc_dir = temporary / "protoc"
        with zipfile.ZipFile(protoc_archive) as archive:
            archive.extractall(protoc_dir)
        protoc = protoc_dir / "bin" / "protoc"
        protoc.chmod(0o755)
        output_dir = temporary / "generated"
        output_dir.mkdir()
        bindings = build_bindings(protoc, proto_file, output_dir)
    return write_or_check_bindings(bindings, scripts_dir, args.check)


if __name__ == "__main__":
    raise SystemExit(main())
