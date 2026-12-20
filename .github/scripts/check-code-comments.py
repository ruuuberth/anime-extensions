#!/usr/bin/env python3

import ast
import io
import re
import subprocess
import sys
import tokenize

CODE_EXTENSIONS = (".kt", ".kts", ".java", ".py", ".pyi")


def run_git(*args):
    result = subprocess.run(
        ["git", *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if result.returncode != 0:
        print(result.stderr.strip(), file=sys.stderr)
        raise SystemExit(result.returncode)
    return result.stdout


def added_lines_from_diff(diff_args):
    diff = run_git(
        "diff",
        "--unified=0",
        "--no-color",
        "--diff-filter=ACMR",
        *diff_args,
    )
    added = {}
    path = None
    new_line = None
    for line in diff.splitlines():
        if line.startswith("diff --git "):
            path = None
            new_line = None
        elif line.startswith("+++ "):
            target = line[4:]
            candidate = target[2:] if target.startswith("b/") else target
            path = candidate if target != "/dev/null" and candidate.endswith(CODE_EXTENSIONS) else None
        elif line.startswith("@@ ") and path:
            match = re.search(r"\+(\d+)(?:,(\d+))?", line)
            if match:
                new_line = int(match.group(1))
        elif path and new_line is not None:
            if line.startswith("+"):
                added.setdefault(path, set()).add(new_line)
                new_line += 1
            elif line.startswith(" "):
                new_line += 1
    return added


def brace_language_comment_lines(text, nested_blocks):
    lines = set()
    length = len(text)
    index = 0
    line = 1
    state = "code"
    block_depth = 0

    while index < length:
        char = text[index]
        if char == "\n":
            line += 1
            index += 1
            if state == "line_comment":
                state = "code"
            continue

        if state == "code":
            if char == "/" and index + 1 < length:
                next_char = text[index + 1]
                if next_char == "/":
                    lines.add(line)
                    state = "line_comment"
                    index += 2
                    continue
                if next_char == "*":
                    lines.add(line)
                    state = "block_comment"
                    block_depth = 1
                    index += 2
                    continue
            if char == '"':
                if text.startswith('"""', index):
                    state = "raw_string"
                    index += 3
                else:
                    state = "string"
                    index += 1
                continue
            if char == "'":
                state = "char"
                index += 1
                continue
            index += 1
            continue

        if state == "line_comment":
            index += 1
            continue

        if state == "block_comment":
            lines.add(line)
            if char == "/" and index + 1 < length and text[index + 1] == "*" and nested_blocks:
                block_depth += 1
                index += 2
                continue
            if char == "*" and index + 1 < length and text[index + 1] == "/":
                block_depth -= 1
                index += 2
                if block_depth == 0:
                    state = "code"
                continue
            index += 1
            continue

        if state in ("string", "char"):
            if char == "\\":
                if index + 1 < length and text[index + 1] == "\n":
                    line += 1
                index += 2
                continue
            if (state == "string" and char == '"') or (state == "char" and char == "'"):
                state = "code"
            index += 1
            continue

        if state == "raw_string":
            if text.startswith('"""', index):
                state = "code"
                index += 3
                continue
            index += 1

    return lines


def python_comment_lines(text):
    lines = set()
    try:
        tree = ast.parse(text)
    except SyntaxError:
        tree = None
    if tree is not None:
        for node in ast.walk(tree):
            if isinstance(node, (ast.Module, ast.ClassDef, ast.FunctionDef, ast.AsyncFunctionDef)):
                body = getattr(node, "body", [])
                if (
                    body
                    and isinstance(body[0], ast.Expr)
                    and isinstance(body[0].value, ast.Constant)
                    and isinstance(body[0].value.value, str)
                ):
                    start = body[0].lineno
                    end = getattr(body[0], "end_lineno", None) or start
                    lines.update(range(start, end + 1))
    try:
        tokens = tokenize.generate_tokens(io.StringIO(text).readline)
        for token in tokens:
            if token.type == tokenize.COMMENT:
                if token.start[0] == 1 and token.string.startswith("#!"):
                    continue
                lines.add(token.start[0])
    except (tokenize.TokenError, IndentationError):
        pass
    return lines


def source_at_revision(path, revision):
    target = f":{path}" if revision == ":" else f"{revision}:{path}"
    return run_git("show", target)


def main():
    args = sys.argv[1:]
    if args == ["--staged"]:
        added = added_lines_from_diff(["--cached"])
        revision = ":"
    elif len(args) == 2:
        base, head = args
        added = added_lines_from_diff([f"{base}...{head}"])
        revision = head
    else:
        print("Usage: check-code-comments.py [--staged | <base> <head>]", file=sys.stderr)
        return 2

    findings = []
    for path in sorted(added):
        text = source_at_revision(path, revision)
        if path.endswith((".py", ".pyi")):
            comment_lines = python_comment_lines(text)
        else:
            comment_lines = brace_language_comment_lines(text, path.endswith((".kt", ".kts")))
        source_lines = text.splitlines()
        for line_number in sorted(added[path] & comment_lines):
            snippet = source_lines[line_number - 1].strip() if line_number - 1 < len(source_lines) else ""
            findings.append((path, line_number, snippet))

    if findings:
        print("Comments and docstrings are not allowed in code:")
        for path, line_number, snippet in findings:
            print(f"  {path}:{line_number}: {snippet}")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
