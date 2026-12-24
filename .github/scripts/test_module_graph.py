import tempfile
import unittest
from pathlib import Path

from module_graph import ModuleIndex


class ModuleGraphTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)

    def tearDown(self):
        self.temp.cleanup()

    def write_build(self, relative_dir, content):
        target = self.root / relative_dir / "build.gradle.kts"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")

    def test_parses_dependency_reference_variants_and_ignores_non_lib_projects(self):
        self.write_build(
            "lib/a",
            """
            dependencies {
                implementation(project(":lib:x"))
                implementation(project( ":lib:y" ))
                implementation(project(path = ":lib:z"))
                implementation(project(path: ':lib:w'))
                implementation(project(":core:common"))
                implementation(project(":lib-multisrc:theme"))
            }
            """,
        )

        index = ModuleIndex.build(self.root)

        self.assertEqual(index.libs["a"].lib_deps, frozenset({"x", "y", "z", "w"}))

    def test_parses_theme_variants(self):
        self.write_build("src/en/one", 'yuzono {\n    theme = "dooplay"\n}\n')
        self.write_build("src/en/two", "yuzono {\n    theme='dooplay'\n}\n")
        self.write_build("src/en/three", 'yuzono {\n    theme   =   "dooplay"\n}\n')
        self.write_build("src/en/four", "yuzono {\n}\n")

        index = ModuleIndex.build(self.root)

        self.assertEqual(index.extensions[("en", "one")].themes, frozenset({"dooplay"}))
        self.assertEqual(index.extensions[("en", "two")].themes, frozenset({"dooplay"}))
        self.assertEqual(index.extensions[("en", "three")].themes, frozenset({"dooplay"}))
        self.assertEqual(index.extensions[("en", "four")].themes, frozenset())

    def test_resolves_transitive_lib_dependents_without_returning_seeds(self):
        self.write_build("lib/base", "")
        self.write_build("lib/mid", 'implementation(project(":lib:base"))\n')
        self.write_build("lib/top", 'implementation(project(":lib:mid"))\n')
        self.write_build("lib/other", "")
        self.write_build("lib/cycle-a", 'implementation(project(":lib:cycle-b"))\n')
        self.write_build("lib/cycle-b", 'implementation(project(":lib:cycle-a"))\n')

        index = ModuleIndex.build(self.root)

        self.assertEqual(index.lib_dependents({"base"}), {"mid", "top"})
        self.assertEqual(index.lib_dependents({"base", "mid"}), {"top"})
        self.assertEqual(index.lib_dependents({"cycle-a"}), {"cycle-b"})
        self.assertEqual(index.lib_dependents({"missing"}), set())
        self.assertEqual(index.lib_dependents(set()), set())

    def test_finds_multisrcs_with_any_matching_lib_dependency(self):
        self.write_build("lib/one", "")
        self.write_build("lib/two", "")
        self.write_build("lib/three", "")
        self.write_build(
            "lib-multisrc/both",
            'implementation(project(":lib:one"))\nimplementation(project(":lib:two"))\n',
        )
        self.write_build("lib-multisrc/one", 'implementation(project(":lib:one"))\n')
        self.write_build("lib-multisrc/none", "")

        index = ModuleIndex.build(self.root)

        self.assertEqual(index.multisrc_dependents({"two"}), {"both"})
        self.assertEqual(index.multisrc_dependents({"one", "two"}), {"both", "one"})
        self.assertEqual(index.multisrc_dependents(set()), set())

    def test_finds_extensions_by_lib_dependency_or_theme(self):
        self.write_build("lib/lib-a", "")
        self.write_build("lib-multisrc/theme-a", "")
        self.write_build(
            "src/en/direct",
            'dependencies { implementation(project(":lib:lib-a")) }\n',
        )
        self.write_build("src/es/themed", 'yuzono { theme = "theme-a" }\n')
        self.write_build(
            "src/es/hybrid",
            'yuzono { theme = "theme-a" }\ndependencies { implementation(project(":lib:lib-a")) }\n',
        )
        self.write_build("src/es/unrelated", 'yuzono { theme = "theme-b" }\n')

        index = ModuleIndex.build(self.root)

        self.assertEqual(
            index.extension_dependents({"lib-a"}, set()),
            {("en", "direct"), ("es", "hybrid")},
        )
        self.assertEqual(
            index.extension_dependents(set(), {"theme-a"}),
            {("es", "themed"), ("es", "hybrid")},
        )
        self.assertEqual(
            index.extension_dependents({"lib-a"}, {"theme-a"}),
            {("en", "direct"), ("es", "themed"), ("es", "hybrid")},
        )
        self.assertEqual(index.extension_dependents(set(), set()), set())

    def test_finds_extensions_by_theme(self):
        self.write_build("src/en/one", 'theme = "shared"\n')
        self.write_build("src/es/two", "theme = 'shared'\n")
        self.write_build("src/es/three", 'theme = "other"\n')

        index = ModuleIndex.build(self.root)

        self.assertEqual(index.extensions_with_theme("shared"), {("en", "one"), ("es", "two")})
        self.assertEqual(index.extensions_with_theme("missing"), set())

    def test_exposes_explicit_module_metadata(self):
        self.write_build("lib/a", "")
        self.write_build("lib-multisrc/theme", "")
        self.write_build("src/en/one", "")

        index = ModuleIndex.build(self.root)

        lib = index.libs["a"]
        self.assertEqual(lib.kind, "lib")
        self.assertEqual(lib.name, "a")
        self.assertIsNone(lib.lang)
        self.assertEqual(lib.build_file, self.root / "lib/a/build.gradle.kts")
        multisrc = index.multisrcs["theme"]
        self.assertEqual(multisrc.kind, "multisrc")
        self.assertEqual(multisrc.name, "theme")
        self.assertIsNone(multisrc.lang)
        self.assertEqual(
            multisrc.build_file, self.root / "lib-multisrc/theme/build.gradle.kts"
        )
        extension = index.extensions[("en", "one")]
        self.assertEqual(extension.kind, "extension")
        self.assertEqual(extension.name, "one")
        self.assertEqual(extension.lang, "en")
        self.assertEqual(
            extension.build_file, self.root / "src/en/one/build.gradle.kts"
        )

    def test_resolves_build_files_through_public_accessors(self):
        self.write_build("lib-multisrc/theme", "")
        self.write_build("src/en/one", "")
        self.write_build("src/es/two", "")

        index = ModuleIndex.build(self.root)

        self.assertEqual(
            index.multisrc_build_file("theme"),
            self.root / "lib-multisrc/theme/build.gradle.kts",
        )
        self.assertEqual(
            index.extension_build_files([("es", "two"), ("en", "one")]),
            [
                self.root / "src/es/two/build.gradle.kts",
                self.root / "src/en/one/build.gradle.kts",
            ],
        )
        with self.assertRaises(KeyError):
            index.multisrc_build_file("missing")

    def test_ignores_directories_without_build_file(self):
        (self.root / "lib" / "empty").mkdir(parents=True)
        (self.root / "src" / "en" / "empty").mkdir(parents=True)

        index = ModuleIndex.build(self.root)

        self.assertEqual(index.libs, {})
        self.assertEqual(index.extensions, {})


if __name__ == "__main__":
    unittest.main()
