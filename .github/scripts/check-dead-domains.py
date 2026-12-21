#!/usr/bin/env python3

import argparse
import re
import socket
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import NamedTuple
from urllib.parse import urlsplit

BASEURL_START_REGEX = re.compile(r"\bbaseUrl\b\s*(=|{)")
ASSIGNED_STRING_REGEX = re.compile(r'\s*"([^"]*)"')
QUOTED_STRING_REGEX = re.compile(r'"([^"]*)"')
MAX_WORKERS = 16
DNS_ATTEMPTS = 2


class BaseUrl(NamedTuple):
    path: Path
    url: str
    host: str


def block_end(text: str, open_index: int) -> int:
    depth = 0
    in_string = False
    index = open_index
    while index < len(text):
        char = text[index]
        if in_string:
            if char == "\\":
                index += 2
                continue
            if char == '"':
                in_string = False
        elif char == '"':
            in_string = True
        elif char == "{":
            depth += 1
        elif char == "}":
            depth -= 1
            if depth == 0:
                return index
        index += 1
    return len(text)


def extract_urls(text: str) -> list[str]:
    urls = []
    for match in BASEURL_START_REGEX.finditer(text):
        if match.group(1) == "=":
            assigned = ASSIGNED_STRING_REGEX.match(text, match.end())
            candidates = [assigned.group(1)] if assigned else []
        else:
            end = block_end(text, match.end() - 1)
            candidates = QUOTED_STRING_REGEX.findall(text[match.end():end])
        for url in candidates:
            if url.startswith(("http://", "https://")):
                urls.append(url)
    return urls


def find_base_urls(root: Path) -> list[BaseUrl]:
    declarations = []
    for build_file in sorted((root / "src").glob("*/*/build.gradle.kts")):
        for url in extract_urls(build_file.read_text(encoding="utf-8")):
            host = urlsplit(url).hostname
            if host:
                declarations.append(
                    BaseUrl(build_file.relative_to(root), url, host.lower())
                )
    return declarations


def resolves(host: str) -> bool | None:
    for attempt in range(DNS_ATTEMPTS):
        try:
            socket.getaddrinfo(host, None)
            return True
        except socket.gaierror as error:
            if error.errno == socket.EAI_AGAIN and attempt + 1 < DNS_ATTEMPTS:
                continue
            if error.errno in (
                socket.EAI_NONAME,
                getattr(socket, "EAI_NODATA", socket.EAI_NONAME),
            ):
                return False
            return None
        except OSError:
            return None
    return None


def check(root: Path) -> tuple[list[BaseUrl], list[BaseUrl], list[BaseUrl]]:
    declarations = find_base_urls(root)
    hosts = sorted({declaration.host for declaration in declarations})
    with ThreadPoolExecutor(max_workers=min(MAX_WORKERS, len(hosts) or 1)) as executor:
        results = dict(zip(hosts, executor.map(resolves, hosts)))
    dead = [
        declaration
        for declaration in declarations
        if results[declaration.host] is False
    ]
    lookup_errors = [
        declaration
        for declaration in declarations
        if results[declaration.host] is None
    ]
    return declarations, dead, lookup_errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path, default=Path("."))
    args = parser.parse_args(argv)
    root = args.root.resolve()
    declarations, dead, lookup_errors = check(root)
    unique_hosts = {declaration.host for declaration in declarations}
    print(f"Checked {len(declarations)} baseUrl URLs ({len(unique_hosts)} unique domains).")
    if dead:
        print(f"Dead baseUrl domains ({len(dead)}):")
        for declaration in dead:
            print(
                f"  {declaration.path.as_posix()}: {declaration.host} ({declaration.url})"
            )
    if lookup_errors:
        print(f"DNS lookup errors ({len(lookup_errors)}):")
        for declaration in lookup_errors:
            print(
                f"  {declaration.path.as_posix()}: {declaration.host} ({declaration.url})"
            )
    if dead or lookup_errors:
        return 1
    print("All baseUrl domains resolve.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
