#!/usr/bin/env python3

import re
import subprocess
import sys
from pathlib import Path

ROOT_FILES = ("build.gradle.kts", "settings.gradle.kts")
ROOT_PREFIXES = ("gradle/build-logic/",)
GLOBAL_PATHS = (".editorconfig", "gradle/libs.versions.toml", "gradle/kei.versions.toml")
MODULE_PATTERNS = (
    (re.compile(r"^src/(?P<lang>\w+)/(?P<extension>\w+)/"), "src/{lang}/{extension}"),
    (re.compile(r"^lib/(?P<name>\w+)/"), "lib/{name}"),
    (re.compile(r"^lib-multisrc/(?P<name>\w+)/"), "lib-multisrc/{name}"),
    (re.compile(r"^core/"), "core"),
)


def run_git(*args):
    try:
        result = subprocess.run(["git", *args], capture_output=True, text=True)
    except OSError as error:
        print(f"Failed to run git: {error}", file=sys.stderr)
        raise SystemExit(1)
    if result.returncode != 0:
        print(result.stderr.strip(), file=sys.stderr)
        raise SystemExit(result.returncode)
    return result.stdout


def spotless_task(path):
    if path in ROOT_FILES or path.startswith(ROOT_PREFIXES):
        return ":spotlessCheck"

    for pattern, project in MODULE_PATTERNS:
        match = pattern.match(path)
        if match is None:
            continue
        module = project.format(**match.groupdict())
        if not Path(module).is_dir():
            continue
        if path.startswith(f"{module}/test/"):
            return ":spotlessCheck"
        return f":{module.replace('/', ':')}:spotlessCheck"
    return None


def main():
    if len(sys.argv) != 3:
        print("Usage: spotless-changed-modules.py <base> <head>", file=sys.stderr)
        return 2

    base, head = sys.argv[1:]
    changed = run_git("diff", "--name-only", "--diff-filter=ACMR", "--end-of-options", f"{base}...{head}").splitlines()
    if any(path in GLOBAL_PATHS for path in changed):
        print("ALL")
        return 0
    tasks = sorted({task for path in changed if (task := spotless_task(path))})
    print(" ".join(tasks))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
