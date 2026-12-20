import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("check-code-comments.py")


def run(*args, cwd):
    return subprocess.run(args, cwd=cwd, capture_output=True, text=True)


class CheckCodeCommentsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.repo = Path(self.temp.name)
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.write("Base.kt", "class Base\n")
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

    def check(self, base, head):
        return run(sys.executable, str(SCRIPT), base, head, cwd=self.repo)

    def test_allows_strings_and_code_without_comments(self):
        base = self.git("rev-parse", "HEAD").strip()
        self.write(
            "Base.kt",
            'class Base {\n    val url = "https://example.com // not a comment"\n    val raw = """/* also not */"""\n}\n',
        )
        self.write("Script.py", 'value = "# not a comment"\n')
        head = self.commit("code only")

        result = self.check(base, head)

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_rejects_kotlin_comments_and_kdoc(self):
        base = self.git("rev-parse", "HEAD").strip()
        self.write(
            "Base.kt",
            "class Base {\n    // line\n    /**\n     * doc\n     */\n    val x = 1 // inline\n}\n",
        )
        head = self.commit("comments")

        result = self.check(base, head)

        self.assertEqual(result.returncode, 1)
        for line in (2, 3, 4, 5, 6):
            self.assertIn(f"Base.kt:{line}", result.stdout)
        self.assertNotIn("Base.kt:1", result.stdout)
        self.assertNotIn("Base.kt:7", result.stdout)

    def test_rejects_python_docstrings_and_comments_but_not_shebang(self):
        base = self.git("rev-parse", "HEAD").strip()
        self.write(
            "script.py",
            '#!/usr/bin/env python3\n"""module doc"""\nvalue = "text"\n\n\ndef f():\n    """function doc"""\n    return 1  # inline\n',
        )
        head = self.commit("python comments")

        result = self.check(base, head)

        self.assertEqual(result.returncode, 1)
        for line in (2, 7, 8):
            self.assertIn(f"script.py:{line}", result.stdout)
        self.assertNotIn("script.py:1", result.stdout)

    def test_staged_mode(self):
        self.write("Base.kt", "class Base {\n    // staged\n}\n")
        self.git("add", "Base.kt")

        result = run(sys.executable, str(SCRIPT), "--staged", cwd=self.repo)

        self.assertEqual(result.returncode, 1)
        self.assertIn("Base.kt:2", result.stdout)


if __name__ == "__main__":
    unittest.main()
