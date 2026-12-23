#!/usr/bin/env python3

import re
import subprocess
import sys
from pathlib import Path

from module_graph import ModuleIndex

VERSION_REGEX = re.compile(r"\b(versionCode =|baseVersionCode =) (\d+)")
BUMPED_FILES: list[Path] = []


def replace_version(match: re.Match) -> str:
    version = int(match[2])
    print(f"{version} -> {version + 1}")
    return f"{match[1]} {version + 1}"


def bump_version(file: Path):
    BUMPED_FILES.append(file)
    with file.open("r+") as f:
        print(f"        {file}: ", end="")
        text = VERSION_REGEX.sub(replace_version, f.read())
        f.seek(0)
        f.write(text)


def commit_changes():
    paths = [str(path.resolve()) for path in BUMPED_FILES]
    subprocess.check_call(["git", "add"] + paths)
    if sys.argv[1] == "--stage-changes":
        print("\nProcessing complete. Changes have been staged but not committed due to --stage-changes flag.")
        return
    commit_message = "[skip ci] chore: Mass-bump on extensions"
    commit_message += f"\n\nCaused by: {sys.argv[1]}"
    subprocess.check_call(["git", "commit", "-m", commit_message])


def print_usage() -> None:
    print("Usage: bump-versions.py [<COMMIT_MESSAGE> | --dry-run | --modify-only | --stage-changes] <file1> <file2> ...")
    print("Examples:"
          "\n  Bump & commit:     bump-versions.py 'chore: Mass bump versions' lib/unpacker/build.gradle.kts src/unpacker/build.gradle.kts"
          "\n  Dry run:           bump-versions.py --dry-run lib/unpacker/build.gradle.kts src/unpacker/build.gradle.kts"
          "\n  Modify only:       bump-versions.py --modify-only lib/unpacker/build.gradle.kts src/unpacker/build.gradle.kts"
          "\n  Stage changes:     bump-versions.py --stage-changes lib/unpacker/build.gradle.kts src/unpacker/build.gradle.kts")


def main() -> None:
    if len(sys.argv) <= 2:
        print_usage()
        sys.exit(1)

    lib_name_extractor_regex = re.compile(r"lib/([a-z0-9-]+)/")
    all_libs_to_process: set[str] = set()
    for match in filter(None, map(lib_name_extractor_regex.search, sys.argv[2:])):
        lib_name = match.group(1)
        if lib_name not in all_libs_to_process:
            all_libs_to_process.add(lib_name)
            print(f"Initial lib for discovery: {lib_name}")

    print("\n--- Starting Dependency Discovery Phase ---")
    index = ModuleIndex.build() if all_libs_to_process else None
    if index is not None:
        discovered = index.lib_dependents(all_libs_to_process)
        for lib_name in sorted(discovered):
            print(f"  Discovered and queued new dependent lib: {lib_name}")
        all_libs_to_process.update(discovered)
    print("\n--- Dependency Discovery Complete ---")

    if not all_libs_to_process:
        print("No libraries (initial or dependent) were identified for processing.")
        return

    print(f"All libraries identified for version bumping: {all_libs_to_process}")
    print("\n--- Starting Version Bumping Phase ---")
    should_bump_theme = sys.argv[1] != "--dry-run"
    files_to_skip_for_single: set[Path] = set()

    for lib_name in sorted(all_libs_to_process):
        project_path = f":lib:{lib_name}"
        print(f"\nProcessing multi-src version bump for library: {project_path}")
        multi_src_names = [
            name
            for name in sorted(index.multisrc_dependents({lib_name}))
            if index.multisrcs[name].build_file not in BUMPED_FILES
        ]
        if not multi_src_names:
            print(f"  No files found matching query '{project_path}' for version bumping.")
            continue
        for multisrc_name in multi_src_names:
            print(f"\n    Bumping multisrc theme: {multisrc_name} (triggered by {project_path})")
            files_to_skip_for_single.update(
                index.extensions[key].build_file
                for key in sorted(index.extensions_with_theme(multisrc_name))
            )
            target_file = index.multisrcs[multisrc_name].build_file
            if should_bump_theme and target_file.exists():
                bump_version(target_file)

    for lib_name in sorted(all_libs_to_process):
        project_path = f":lib:{lib_name}"
        print(f"\nProcessing single extension version bump for library: {project_path}")
        single_files = [
            index.extensions[key].build_file
            for key in sorted(index.extension_dependents({lib_name}, set()))
            if index.extensions[key].build_file not in BUMPED_FILES
        ]
        if not single_files:
            print(f"  No files found matching query '{project_path}' for version bumping.")
            continue
        for build_file in single_files:
            if build_file in files_to_skip_for_single:
                continue
            print(f"\n    Bumping single extension: {build_file} (triggered by {project_path})")
            if should_bump_theme:
                bump_version(build_file)

    if len(BUMPED_FILES) > 0:
        if sys.argv[1] == "--modify-only":
            print("\nProcessing complete. Files were modified but not staged or committed due to --modify-only flag.")
        else:
            commit_changes()
    else:
        print("\nProcessing complete. No files were bumped.")


if __name__ == "__main__":
    main()
