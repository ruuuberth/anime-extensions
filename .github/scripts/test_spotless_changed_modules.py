import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("spotless-changed-modules.py")


def run(*args, cwd):
    return subprocess.run(args, cwd=cwd, capture_output=True, text=True)


class SpotlessChangedModulesTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.repo = Path(self.temp.name)
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.write("README.md", "base\n")
        self.commit("base")

    def tearDown(self):
        self.temp.cleanup()

    def git(self, *args):
        result = run("git", *args, cwd=self.repo)
        self.assertEqual(result.returncode, 0, result.stderr)
        return result.stdout

    def write(self, path, content):
        target = self.repo / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")

    def commit(self, message):
        self.git("add", ".")
        result = run("git", "commit", "-q", "-m", message, cwd=self.repo)
        self.assertEqual(result.returncode, 0, result.stderr)
        return self.git("rev-parse", "HEAD").strip()

    def tasks(self, base, head):
        result = run(sys.executable, str(SCRIPT), base, head, cwd=self.repo)
        self.assertEqual(result.returncode, 0, result.stderr)
        return set(result.stdout.split())

    def test_maps_changed_extension_file_to_its_spotless_task(self):
        self.write("src/all/animexin/src/Foo.kt", "val x = 1\n")
        base = self.commit("extension")
        self.write("src/all/animexin/src/Foo.kt", "val x = 2\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), {":src:all:animexin:spotlessCheck"})

    def test_maps_shared_modules_and_root_build_files(self):
        self.write("lib/foo/src/Foo.kt", "val x = 1\n")
        self.write("lib-multisrc/bar/src/Bar.kt", "val x = 1\n")
        self.write("core/src/Core.kt", "val x = 1\n")
        self.write("build.gradle.kts", "val x = 1\n")
        base = self.commit("files")
        self.write("lib/foo/src/Foo.kt", "val x = 2\n")
        self.write("lib-multisrc/bar/src/Bar.kt", "val x = 2\n")
        self.write("core/src/Core.kt", "val x = 2\n")
        self.write("build.gradle.kts", "val x = 2\n")
        head = self.commit("change")

        self.assertEqual(
            self.tasks(base, head),
            {
                ":lib:foo:spotlessCheck",
                ":lib-multisrc:bar:spotlessCheck",
                ":core:spotlessCheck",
                ":spotlessCheck",
            },
        )

    def test_maps_extension_test_files_to_module_task(self):
        self.write("src/all/animexin/test/kotlin/FooTest.kt", "val x = 1\n")
        base = self.commit("test")
        self.write("src/all/animexin/test/kotlin/FooTest.kt", "val x = 2\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), {":src:all:animexin:spotlessCheck"})

    def test_maps_library_test_files_to_module_task(self):
        self.write("lib/foo/test/kotlin/FooTest.kt", "val x = 1\n")
        base = self.commit("test")
        self.write("lib/foo/test/kotlin/FooTest.kt", "val x = 2\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), {":lib:foo:spotlessCheck"})

    def test_maps_build_logic_and_settings_files_to_root_task(self):
        self.write("gradle/build-logic/src/Plugin.kt", "val x = 1\n")
        self.write("settings.gradle.kts", "val x = 1\n")
        base = self.commit("files")
        self.write("gradle/build-logic/src/Plugin.kt", "val x = 2\n")
        self.write("settings.gradle.kts", "val x = 2\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), {":spotlessCheck"})

    def test_deduplicates_tasks_for_multiple_files_in_one_module(self):
        self.write("src/es/legionanime/src/A.kt", "val a = 1\n")
        self.write("src/es/legionanime/src/B.kt", "val b = 1\n")
        base = self.commit("files")
        self.write("src/es/legionanime/src/A.kt", "val a = 2\n")
        self.write("src/es/legionanime/src/B.kt", "val b = 2\n")
        self.write("src/es/legionanime/build.gradle.kts", "val c = 2\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), {":src:es:legionanime:spotlessCheck"})

    def test_ignores_files_without_a_spotless_task(self):
        self.write("compiler/src/Main.kt", "val x = 1\n")
        self.write("common/AndroidManifest.xml", "<manifest/>\n")
        base = self.commit("files")
        self.write("compiler/src/Main.kt", "val x = 2\n")
        self.write("common/AndroidManifest.xml", "<manifest />\n")
        self.write("README.md", "changed\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), set())

    def test_ignores_format_config_changes(self):
        self.write(".editorconfig", "root = true\n")
        self.write("gradle/libs.versions.toml", 'ktlint = "1.8.0"\n')
        self.write("gradle/kei.versions.toml", 'ktlint = "1.8.0"\n')
        base = self.commit("config")
        self.write(".editorconfig", "root = false\n")
        self.write("gradle/libs.versions.toml", 'ktlint = "1.9.0"\n')
        self.write("gradle/kei.versions.toml", 'ktlint = "1.9.0"\n')
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), set())

    def test_format_config_change_does_not_override_module_tasks(self):
        self.write("src/all/animexin/src/Foo.kt", "val x = 1\n")
        self.write(".editorconfig", "root = true\n")
        base = self.commit("files")
        self.write("src/all/animexin/src/Foo.kt", "val x = 2\n")
        self.write(".editorconfig", "root = false\n")
        head = self.commit("change")

        self.assertEqual(self.tasks(base, head), {":src:all:animexin:spotlessCheck"})

    def test_reports_missing_git_without_traceback(self):
        result = subprocess.run(
            [sys.executable, str(SCRIPT), "HEAD", "HEAD"],
            cwd=self.repo,
            capture_output=True,
            text=True,
            env={"PATH": ""},
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("Failed to run git", result.stderr)
        self.assertIn("No such file or directory", result.stderr)
        self.assertNotIn("Traceback", result.stderr)

    def test_rejects_option_like_refs(self):
        result = run(sys.executable, str(SCRIPT), "--output=evil", "HEAD", cwd=self.repo)

        self.assertNotEqual(result.returncode, 0)
        self.assertFalse((self.repo / "evil").exists())
        self.assertFalse((self.repo / "evil...HEAD").exists())

    def test_ignores_deleted_files_and_modules(self):
        self.write("src/all/deleted/src/Deleted.kt", "val x = 1\n")
        self.write("src/all/kept/src/File.kt", "val x = 1\n")
        base = self.commit("files")
        (self.repo / "src/all/deleted/src/Deleted.kt").unlink()
        (self.repo / "src/all/kept/src/File.kt").unlink()
        head = self.commit("delete")

        self.assertEqual(self.tasks(base, head), set())


if __name__ == "__main__":
    unittest.main()
