import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("bump-versions.py")


def run(command, cwd, check=True):
    return subprocess.run(command, cwd=cwd, capture_output=True, text=True, check=check)


class BumpVersionsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.repo = Path(self.temp.name)
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.write(
            "lib/base/build.gradle.kts",
            "yuzono {\n    versionCode = 1\n}\n",
        )
        self.write(
            "lib/mid/build.gradle.kts",
            'yuzono {\n    versionCode = 10\n}\ndependencies {\n    implementation(project(":lib:base"))\n}\n',
        )
        self.write(
            "lib/top/build.gradle.kts",
            'yuzono {\n    versionCode = 20\n}\ndependencies {\n    implementation(project(":lib:mid"))\n}\n',
        )
        self.write(
            "lib-multisrc/theme-a/build.gradle.kts",
            'yuzono {\n    baseVersionCode = 5\n}\ndependencies {\n    implementation(project(":lib:base"))\n    implementation(project(":lib:mid"))\n}\n',
        )
        self.write(
            "lib-multisrc/theme-b/build.gradle.kts",
            'yuzono {\n    baseVersionCode = 7\n}\ndependencies {\n    implementation(project(":lib:other"))\n}\n',
        )
        self.write(
            "src/en/direct/build.gradle.kts",
            'yuzono {\n    versionCode = 3\n}\ndependencies {\n    implementation(project(":lib:base"))\n}\n',
        )
        self.write(
            "src/es/themed/build.gradle.kts",
            'yuzono {\n    versionCode = 4\n    theme = "theme-a"\n}\n',
        )
        self.write(
            "src/es/hybrid/build.gradle.kts",
            'yuzono {\n    versionCode = 6\n    theme = "theme-a"\n}\ndependencies {\n    implementation(project(":lib:base"))\n}\n',
        )
        self.write(
            "src/es/unrelated/build.gradle.kts",
            "yuzono {\n    versionCode = 2\n}\n",
        )
        self.write(
            "lib/other/build.gradle.kts",
            "yuzono {\n    versionCode = 30\n}\n",
        )
        self.git("add", ".")
        self.git("commit", "-q", "-m", "fixture")

    def tearDown(self):
        self.temp.cleanup()

    def git(self, *args):
        return run(["git", *args], self.repo).stdout

    def write(self, relative_path, content):
        target = self.repo / relative_path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")

    def bump(self, *args):
        return run(
            [sys.executable, str(SCRIPT), *args],
            self.repo,
            check=False,
        )

    def version_code(self, relative_path):
        content = (self.repo / relative_path).read_text(encoding="utf-8")
        for line in content.splitlines():
            if line.strip().startswith(("versionCode =", "baseVersionCode =")):
                return int(line.split("=")[1])
        raise AssertionError(f"no version in {relative_path}")

    def test_modify_only_bumps_each_dependent_once_and_skips_hybrid_extension(self):
        result = self.bump("--modify-only", "lib/base/build.gradle.kts")

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(self.version_code("lib/base/build.gradle.kts"), 1)
        self.assertEqual(self.version_code("lib/mid/build.gradle.kts"), 10)
        self.assertEqual(self.version_code("lib/top/build.gradle.kts"), 20)
        self.assertEqual(self.version_code("lib-multisrc/theme-a/build.gradle.kts"), 6)
        self.assertEqual(self.version_code("lib-multisrc/theme-b/build.gradle.kts"), 7)
        self.assertEqual(self.version_code("src/en/direct/build.gradle.kts"), 4)
        self.assertEqual(self.version_code("src/es/themed/build.gradle.kts"), 4)
        self.assertEqual(self.version_code("src/es/hybrid/build.gradle.kts"), 6)
        self.assertEqual(self.version_code("src/es/unrelated/build.gradle.kts"), 2)

    def test_dry_run_leaves_all_files_unchanged(self):
        before = {
            path: (self.repo / path).read_text(encoding="utf-8")
            for path in [
                "lib/mid/build.gradle.kts",
                "lib-multisrc/theme-a/build.gradle.kts",
                "src/en/direct/build.gradle.kts",
            ]
        }

        result = self.bump("--dry-run", "lib/base/build.gradle.kts")

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        for path, content in before.items():
            self.assertEqual((self.repo / path).read_text(encoding="utf-8"), content)

    def test_stage_changes_stages_files_without_committing(self):
        head = self.git("rev-parse", "HEAD").strip()

        result = self.bump("--stage-changes", "lib/base/build.gradle.kts")

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(self.git("rev-parse", "HEAD").strip(), head)
        staged = self.git("diff", "--cached", "--name-only").splitlines()
        self.assertEqual(
            sorted(staged),
            sorted(
                [
                    "lib-multisrc/theme-a/build.gradle.kts",
                    "src/en/direct/build.gradle.kts",
                ]
            ),
        )

    def test_commit_message_names_triggering_change(self):
        result = self.bump("causa de prueba", "lib/base/build.gradle.kts")

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        message = self.git("log", "-1", "--pretty=%B")
        self.assertIn("[skip ci] chore: Mass-bump on extensions", message)
        self.assertIn("Caused by: causa de prueba", message)

    def test_non_lib_arguments_do_not_touch_files(self):
        before = (self.repo / "src/en/direct/build.gradle.kts").read_text(encoding="utf-8")

        result = self.bump("--modify-only", "src/en/direct/build.gradle.kts")

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertIn("No libraries (initial or dependent) were identified for processing.", result.stdout)
        self.assertEqual(
            (self.repo / "src/en/direct/build.gradle.kts").read_text(encoding="utf-8"),
            before,
        )


if __name__ == "__main__":
    unittest.main()
