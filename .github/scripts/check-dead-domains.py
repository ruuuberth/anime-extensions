#!/usr/bin/env python3

import argparse
import json
import re
import socket
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import NamedTuple
from urllib.parse import urlsplit

MAX_WORKERS = 16
DNS_ATTEMPTS = 2
INDEX_PACKAGE_PREFIX = "eu.kanade.tachiyomi.animeextension."
ID_REGEX = re.compile(r"[0-9][0-9_]*[Ll]?")


class BaseUrl(NamedTuple):
    path: Path
    url: str
    host: str


class InvalidUrl(NamedTuple):
    path: Path
    url: str
    reason: str


class Source(NamedTuple):
    name: str | None
    lang: str | None
    base_url: str
    id: int | None
    urls: tuple[str, ...]


class Module(NamedTuple):
    key: str
    path: Path
    name: str | None
    sources: tuple[Source, ...]


class PublishedSource(NamedTuple):
    name: str
    lang: str
    base_url: str
    id: str


class PublishedExtension(NamedTuple):
    name: str
    sources: tuple[PublishedSource, ...]


class Token(NamedTuple):
    kind: str
    value: str
    dynamic: bool = False


class ParseError(ValueError):
    pass


class PublishedIndexError(ValueError):
    pass


def tokenize(text: str) -> list[Token]:
    tokens = []
    index = 0
    length = len(text)
    while index < length:
        char = text[index]
        if char.isspace():
            index += 1
            continue
        if text.startswith("//", index):
            newline = text.find("\n", index + 2)
            index = length if newline == -1 else newline + 1
            continue
        if text.startswith("/*", index):
            depth = 1
            index += 2
            while index < length and depth:
                if text.startswith("/*", index):
                    depth += 1
                    index += 2
                elif text.startswith("*/", index):
                    depth -= 1
                    index += 2
                else:
                    index += 1
            if depth:
                raise ParseError("unterminated block comment")
            continue
        if text.startswith('"""', index):
            end = text.find('"""', index + 3)
            if end == -1:
                raise ParseError("unterminated raw string")
            value = text[index + 3:end]
            tokens.append(Token("STRING", value, "$" in value))
            index = end + 3
            continue
        if char == '"':
            index += 1
            value = []
            dynamic = False
            while index < length:
                char = text[index]
                if char == "\\":
                    if index + 1 >= length:
                        raise ParseError("unterminated string")
                    value.append(text[index + 1])
                    index += 2
                    continue
                if char == '"':
                    index += 1
                    break
                if char == "\n":
                    raise ParseError("unterminated string")
                if char == "$":
                    dynamic = True
                value.append(char)
                index += 1
            else:
                raise ParseError("unterminated string")
            tokens.append(Token("STRING", "".join(value), dynamic))
            continue
        if char == "'":
            index += 1
            if index < length and text[index] == "\\":
                index += 2
            else:
                index += 1
            if index >= length or text[index] != "'":
                raise ParseError("unterminated character literal")
            index += 1
            continue
        if char.isalpha() or char == "_":
            start = index
            index += 1
            while index < length and (text[index].isalnum() or text[index] == "_"):
                index += 1
            tokens.append(Token("IDENT", text[start:index]))
            continue
        if char.isdigit():
            start = index
            index += 1
            while index < length and (text[index].isdigit() or text[index] == "_"):
                index += 1
            if index < length and text[index] in "Ll":
                index += 1
            tokens.append(Token("NUMBER", text[start:index]))
            continue
        tokens.append(Token("SYMBOL", char))
        index += 1
    return tokens


def matching(tokens: list[Token], open_index: int, opening: str, closing: str) -> int:
    depth = 0
    for index in range(open_index, len(tokens)):
        token = tokens[index]
        if token.kind != "SYMBOL":
            continue
        if token.value == opening:
            depth += 1
        elif token.value == closing:
            depth -= 1
            if depth == 0:
                return index
    raise ParseError(f"unmatched {opening}")


def find_block(tokens: list[Token], name: str) -> tuple[int, int]:
    blocks = []
    for index in range(len(tokens) - 1):
        if (
            tokens[index].kind == "IDENT"
            and tokens[index].value == name
            and tokens[index + 1].kind == "SYMBOL"
            and tokens[index + 1].value == "{"
        ):
            blocks.append((index + 1, matching(tokens, index + 1, "{", "}")))
    if len(blocks) != 1:
        raise ParseError(f"expected one {name} block")
    return blocks[0]


def source_block_starts(tokens: list[Token]) -> list[int]:
    return [
        index
        for index in range(len(tokens) - 1)
        if tokens[index].kind == "IDENT"
        and tokens[index].value == "source"
        and tokens[index + 1].kind == "SYMBOL"
        and tokens[index + 1].value == "{"
    ]


def static_string_token(token: Token, field: str) -> str:
    if token.kind != "STRING" or token.dynamic:
        raise ParseError(f"{field} must be a static string")
    return token.value


def static_string(tokens: list[Token], index: int, field: str) -> str:
    if index >= len(tokens):
        raise ParseError(f"{field} must be a static string")
    value = static_string_token(tokens[index], field)
    if (
        index + 1 < len(tokens)
        and tokens[index + 1].kind == "SYMBOL"
        and tokens[index + 1].value in ("+", ".")
    ):
        raise ParseError(f"{field} must be a static string")
    return value


def explicit_id(tokens: list[Token], index: int) -> int:
    if index >= len(tokens):
        raise ParseError("id must be an explicit Long literal")
    token = tokens[index]
    if token.kind != "NUMBER" or not ID_REGEX.fullmatch(token.value):
        raise ParseError("id must be an explicit Long literal")
    if (
        index + 1 < len(tokens)
        and tokens[index + 1].kind == "SYMBOL"
        and tokens[index + 1].value in ("+", ".")
    ):
        raise ParseError("id must be an explicit Long literal")
    value = token.value[:-1] if token.value.endswith(("L", "l")) else token.value
    return int(value.replace("_", ""))


def call_arguments(tokens: list[Token], start: int, end: int) -> list[list[Token]]:
    arguments = []
    current = []
    depth = 0
    for index in range(start, end):
        token = tokens[index]
        if token.kind == "SYMBOL":
            if token.value in "([{":
                depth += 1
            elif token.value in ")]}":
                depth -= 1
                if depth < 0:
                    raise ParseError("unmatched delimiter in baseUrl block")
            elif token.value == "," and depth == 0:
                if not current:
                    raise ParseError("empty argument in baseUrl block")
                arguments.append(current)
                current = []
                continue
        current.append(token)
    if depth != 0:
        raise ParseError("unmatched delimiter in baseUrl block")
    if current:
        arguments.append(current)
    return arguments


def parse_base_url_block(tokens: list[Token], start: int, end: int) -> tuple[str, ...]:
    urls = []
    index = start
    while index < end:
        token = tokens[index]
        if token.kind == "SYMBOL" and token.value == ";":
            index += 1
            continue
        if token.kind != "IDENT" or token.value not in ("custom", "mirrors"):
            raise ParseError(
                "baseUrl block must contain only custom(...) or mirrors(...)"
            )
        if (
            index + 1 >= end
            or tokens[index + 1].kind != "SYMBOL"
            or tokens[index + 1].value != "("
        ):
            raise ParseError(f"{token.value} must contain static strings")
        close = matching(tokens, index + 1, "(", ")")
        if close > end:
            raise ParseError("unmatched parenthesis in baseUrl block")
        arguments = call_arguments(tokens, index + 2, close)
        if token.value == "custom":
            if len(arguments) != 1 or len(arguments[0]) != 1:
                raise ParseError("custom must contain one static URL")
            urls.append(static_string_token(arguments[0][0], "custom URL"))
        else:
            if not arguments:
                raise ParseError("mirrors must contain at least one static URL")
            for argument in arguments:
                if len(argument) == 1:
                    urls.append(static_string_token(argument[0], "mirror URL"))
                elif (
                    len(argument) == 3
                    and argument[1].kind == "IDENT"
                    and argument[1].value == "to"
                ):
                    static_string_token(argument[0], "mirror label")
                    urls.append(static_string_token(argument[2], "mirror URL"))
                else:
                    raise ParseError(
                        'mirrors arguments must be static URLs or "label" to "url" pairs'
                    )
        index = close + 1
    if not urls:
        raise ParseError("baseUrl block has no static URLs")
    return tuple(urls)


def parse_source(
    tokens: list[Token], open_index: int, close_index: int, module_name: str | None
) -> Source:
    name = None
    lang = None
    base_url = ""
    source_id = None
    urls = ()
    index = open_index + 1
    while index < close_index:
        token = tokens[index]
        if token.kind == "SYMBOL" and token.value == ";":
            index += 1
            continue
        if token.kind == "IDENT" and index + 1 < close_index:
            following = tokens[index + 1]
            if following.kind == "SYMBOL" and following.value == "=":
                if token.value == "name":
                    name = static_string(tokens, index + 2, "name")
                elif token.value == "lang":
                    lang = static_string(tokens, index + 2, "lang")
                elif token.value == "baseUrl":
                    value = static_string(tokens, index + 2, "baseUrl")
                    base_url = value
                    urls = (value,) if value else ()
                elif token.value == "id":
                    source_id = explicit_id(tokens, index + 2)
                index += 2
                continue
            if following.kind == "SYMBOL" and following.value == "{":
                close = matching(tokens, index + 1, "{", "}")
                if close > close_index:
                    raise ParseError("unmatched block in source")
                if token.value == "baseUrl":
                    urls = parse_base_url_block(tokens, index + 2, close)
                    base_url = urls[0]
                index = close + 1
                continue
        index += 1
    if name is None:
        name = module_name
    return Source(name, lang, base_url, source_id, urls)


def parse_module_file(build_file: Path, root: Path) -> Module:
    relative = build_file.relative_to(root)
    tokens = tokenize(build_file.read_text(encoding="utf-8"))
    yuzono_open, yuzono_close = find_block(tokens, "yuzono")
    module_name = None
    source_spans = []
    index = yuzono_open + 1
    while index < yuzono_close:
        token = tokens[index]
        if token.kind == "SYMBOL" and token.value == ";":
            index += 1
            continue
        if token.kind == "IDENT" and index + 1 < yuzono_close:
            following = tokens[index + 1]
            if following.kind == "SYMBOL" and following.value == "=":
                if token.value == "name":
                    module_name = static_string(tokens, index + 2, "name")
                index += 2
                continue
            if following.kind == "SYMBOL" and following.value == "{":
                close = matching(tokens, index + 1, "{", "}")
                if close > yuzono_close:
                    raise ParseError("unmatched block in yuzono")
                if token.value == "source":
                    source_spans.append((index + 1, close))
                index = close + 1
                continue
        index += 1
    if len(source_spans) != len(source_block_starts(tokens)):
        raise ParseError("non-static source declarations are not supported")
    sources = tuple(
        parse_source(tokens, open_index, close_index, module_name)
        for open_index, close_index in source_spans
    )
    key = f"{relative.parent.parent.name}.{relative.parent.name}"
    return Module(key, relative, module_name, sources)


def load_modules(root: Path) -> tuple[list[Path], list[Module], list[tuple[Path, str]]]:
    build_files = sorted((root / "src").glob("*/*/build.gradle.kts"))
    modules = []
    errors = []
    for build_file in build_files:
        try:
            modules.append(parse_module_file(build_file, root))
        except (OSError, UnicodeDecodeError, ParseError) as error:
            errors.append((build_file.relative_to(root), str(error)))
    return build_files, modules, errors


def url_host(url: str) -> str:
    if not url.startswith(("http://", "https://")):
        raise ValueError("URL must start with http:// or https://")
    host = urlsplit(url).hostname
    if not host:
        raise ValueError("URL has no hostname")
    return host.lower()


def find_base_urls(modules: list[Module]) -> tuple[list[BaseUrl], list[InvalidUrl]]:
    declarations = []
    invalid_urls = []
    for module in modules:
        for source in module.sources:
            for url in source.urls:
                try:
                    host = url_host(url)
                except ValueError as error:
                    invalid_urls.append(InvalidUrl(module.path, url, str(error)))
                else:
                    declarations.append(BaseUrl(module.path, url, host))
    return declarations, invalid_urls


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


def check(
    modules: list[Module],
) -> tuple[list[BaseUrl], list[BaseUrl], list[BaseUrl], list[InvalidUrl]]:
    declarations, invalid_urls = find_base_urls(modules)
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
    return declarations, dead, lookup_errors, invalid_urls


def load_published_index(path: Path) -> dict[str, PublishedExtension]:
    try:
        text = path.read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError) as error:
        raise PublishedIndexError(
            f"cannot read published index {path}: {error}"
        ) from error
    try:
        data = json.loads(text)
    except json.JSONDecodeError as error:
        raise PublishedIndexError(
            f"invalid JSON in published index {path}: {error}"
        ) from error
    if not isinstance(data, list):
        raise PublishedIndexError(
            f"published index {path} must contain a list of extensions"
        )
    extensions = {}
    for position, entry in enumerate(data, 1):
        if not isinstance(entry, dict):
            raise PublishedIndexError(
                f"published index entry {position} must be an object"
            )
        package = entry.get("pkg")
        if not isinstance(package, str) or not package.startswith(INDEX_PACKAGE_PREFIX):
            raise PublishedIndexError(
                f"published index entry {position} has an unsupported pkg"
            )
        key = package.removeprefix(INDEX_PACKAGE_PREFIX)
        if not key:
            raise PublishedIndexError(
                f"published index entry {position} has an empty module name"
            )
        if key in extensions:
            raise PublishedIndexError(
                f"published index contains duplicate module {key}"
            )
        name = entry.get("name")
        if not isinstance(name, str):
            raise PublishedIndexError(
                f"published index entry {position} must include a string name"
            )
        sources = entry.get("sources")
        if not isinstance(sources, list):
            raise PublishedIndexError(
                f"published index entry {position} must include a sources list"
            )
        published_sources = []
        for source_position, source in enumerate(sources, 1):
            if not isinstance(source, dict):
                raise PublishedIndexError(
                    f"published index entry {position} source {source_position} must be an object"
                )
            source_name = source.get("name")
            source_lang = source.get("lang")
            base_url = source.get("baseUrl")
            source_id = source.get("id")
            if (
                not isinstance(source_name, str)
                or not isinstance(source_lang, str)
                or not isinstance(base_url, str)
                or not isinstance(source_id, (str, int))
                or isinstance(source_id, bool)
            ):
                raise PublishedIndexError(
                    f"published index entry {position} source {source_position} is missing name, lang, baseUrl or id"
                )
            published_sources.append(
                PublishedSource(source_name, source_lang, base_url, str(source_id))
            )
        extensions[key] = PublishedExtension(name, tuple(published_sources))
    return extensions


def compare_index(
    modules: list[Module], published: dict[str, PublishedExtension]
) -> list[str]:
    issues = []
    modules_by_key = {module.key: module for module in modules}
    for key in sorted(set(modules_by_key) - set(published)):
        module = modules_by_key[key]
        issues.append(
            f"{module.path.as_posix()}: module {key} is missing from the published index"
        )
    for key in sorted(set(published) - set(modules_by_key)):
        issues.append(f"published index contains unknown module {key}")
    for key in sorted(set(modules_by_key) & set(published)):
        module = modules_by_key[key]
        extension = published[key]
        path = module.path.as_posix()
        if module.name is None:
            issues.append(f"{path}: module {key} does not define a name")
        else:
            expected_name = f"Aniyomi: {module.name}"
            if extension.name != expected_name:
                issues.append(
                    f"{path}: extension name is {expected_name!r} in source but {extension.name!r} in the published index"
                )
        if len(module.sources) != len(extension.sources):
            issues.append(
                f"{path}: source count is {len(module.sources)} in source but {len(extension.sources)} in the published index"
            )
            continue
        for position, (source, published_source) in enumerate(
            zip(module.sources, extension.sources), 1
        ):
            if source.name != published_source.name:
                issues.append(
                    f"{path}: source {position} name is {source.name!r} in source but {published_source.name!r} in the published index"
                )
            if source.lang != published_source.lang:
                issues.append(
                    f"{path}: source {position} lang is {source.lang!r} in source but {published_source.lang!r} in the published index"
                )
            if source.base_url != published_source.base_url:
                issues.append(
                    f"{path}: source {position} baseUrl is {source.base_url!r} in source but {published_source.base_url!r} in the published index"
                )
            if source.id is not None and str(source.id) != published_source.id:
                issues.append(
                    f"{path}: source {position} id is {source.id} in source but {published_source.id} in the published index"
                )
    return issues


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--index", type=Path)
    args = parser.parse_args(argv)
    root = args.root.resolve()
    build_files, modules, parse_errors = load_modules(root)
    if not build_files:
        print(f"No extension modules found under {root / 'src'}.")
        return 1
    declarations, dead, lookup_errors, invalid_urls = check(modules)
    unique_hosts = {declaration.host for declaration in declarations}
    print(f"Checked {len(declarations)} baseUrl URLs ({len(unique_hosts)} unique domains).")
    if invalid_urls:
        print(f"Invalid baseUrl URLs ({len(invalid_urls)}):")
        for invalid in invalid_urls:
            print(f"  {invalid.path.as_posix()}: {invalid.url} ({invalid.reason})")
    if parse_errors:
        print(f"Source parse errors ({len(parse_errors)}):")
        for path, message in parse_errors:
            print(f"  {path.as_posix()}: {message}")
    if dead:
        dead_hosts = {declaration.host for declaration in dead}
        print(f"Dead baseUrl domains ({len(dead_hosts)}):")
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
    index_errors = []
    if args.index is not None:
        try:
            published = load_published_index(args.index)
        except PublishedIndexError as error:
            index_errors.append(str(error))
        else:
            index_errors.extend(compare_index(modules, published))
    if index_errors:
        print(f"Index coherence errors ({len(index_errors)}):")
        for issue in index_errors:
            print(f"  {issue}")
    if dead or lookup_errors or invalid_urls or parse_errors or index_errors:
        return 1
    print("All baseUrl domains resolve.")
    if args.index is not None:
        print("Published index matches source modules.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
