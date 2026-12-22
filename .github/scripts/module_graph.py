from dataclasses import dataclass
from pathlib import Path
from typing import Iterable
import re

PROJECT_REFERENCE = re.compile(r"""project\s*\(\s*(?:path\s*[:=]\s*)?["']([^"']+)["']\s*\)""")
THEME_DECLARATION = re.compile(r"""theme\s*=\s*["']([^"']+)["']""")
LIB_PROJECT_PREFIX = ":lib:"


@dataclass(frozen=True)
class BuildModule:
    build_file: Path
    lib_deps: frozenset[str]
    themes: frozenset[str]


def parse_build_file(path: Path) -> tuple[frozenset[str], frozenset[str]]:
    content = path.read_text("utf-8")
    lib_deps = frozenset(
        reference[len(LIB_PROJECT_PREFIX):]
        for reference in PROJECT_REFERENCE.findall(content)
        if reference.startswith(LIB_PROJECT_PREFIX)
    )
    themes = frozenset(THEME_DECLARATION.findall(content))
    return lib_deps, themes


class ModuleIndex:
    def __init__(
        self,
        libs: dict[str, BuildModule],
        multisrcs: dict[str, BuildModule],
        extensions: dict[tuple[str, str], BuildModule],
    ):
        self.libs = libs
        self.multisrcs = multisrcs
        self.extensions = extensions
        reverse_lib_deps: dict[str, set[str]] = {}
        for lib_name, module in libs.items():
            for dependency in module.lib_deps:
                reverse_lib_deps.setdefault(dependency, set()).add(lib_name)
        self._reverse_lib_deps = reverse_lib_deps

    @classmethod
    def build(cls, root: Path = Path(".")) -> "ModuleIndex":
        libs = {
            build_file.parent.name: BuildModule(build_file, lib_deps, themes)
            for build_file, lib_deps, themes in cls._scan(root, "lib/*/build.gradle.kts")
        }
        multisrcs = {
            build_file.parent.name: BuildModule(build_file, lib_deps, themes)
            for build_file, lib_deps, themes in cls._scan(
                root, "lib-multisrc/*/build.gradle.kts"
            )
        }
        extensions = {
            (build_file.parent.parent.name, build_file.parent.name): BuildModule(
                build_file, lib_deps, themes
            )
            for build_file, lib_deps, themes in cls._scan(
                root, "src/*/*/build.gradle.kts"
            )
        }
        return cls(libs, multisrcs, extensions)

    @staticmethod
    def _scan(root: Path, pattern: str):
        for build_file in sorted(root.glob(pattern)):
            lib_deps, themes = parse_build_file(build_file)
            yield build_file, lib_deps, themes

    def lib_dependents(self, seeds: Iterable[str]) -> set[str]:
        seed_set = set(seeds)
        dependents: set[str] = set()
        pending = list(seed_set)
        while pending:
            lib_name = pending.pop()
            for dependent in self._reverse_lib_deps.get(lib_name, ()):
                if dependent in seed_set or dependent in dependents:
                    continue
                dependents.add(dependent)
                pending.append(dependent)
        return dependents

    def multisrc_dependents(self, libs: Iterable[str]) -> set[str]:
        lib_set = set(libs)
        return {
            name
            for name, module in self.multisrcs.items()
            if module.lib_deps & lib_set
        }

    def extension_dependents(
        self, libs: Iterable[str], multisrcs: Iterable[str]
    ) -> set[tuple[str, str]]:
        lib_set = set(libs)
        multisrc_set = set(multisrcs)
        return {
            key
            for key, module in self.extensions.items()
            if module.lib_deps & lib_set or module.themes & multisrc_set
        }

    def extensions_with_theme(self, theme: str) -> set[tuple[str, str]]:
        return {
            key
            for key, module in self.extensions.items()
            if theme in module.themes
        }
