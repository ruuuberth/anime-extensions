import contextlib
import importlib.util
import io
import socket
import tempfile
import unittest
from pathlib import Path
from unittest import mock

SCRIPT = Path(__file__).with_name("check-dead-domains.py")
SPEC = importlib.util.spec_from_file_location("check_dead_domains", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

ADDRESSES = [(socket.AF_INET, socket.SOCK_STREAM, 6, "", ("127.0.0.1", 0))]


class CheckDeadDomainsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.queried = []

    def tearDown(self):
        self.temp.cleanup()

    def write(self, path, content):
        target = self.root / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")

    def resolver(self, dead_hosts):
        def getaddrinfo(host, port, *args, **kwargs):
            self.queried.append(host)
            if host in dead_hosts:
                raise socket.gaierror(socket.EAI_NONAME, "Name or service not known")
            return ADDRESSES

        return getaddrinfo

    def run_check(self, dead_hosts):
        output = io.StringIO()
        with mock.patch("socket.getaddrinfo", side_effect=self.resolver(set(dead_hosts))):
            with contextlib.redirect_stdout(output):
                status = MODULE.main(["--root", str(self.root)])
        return status, output.getvalue()

    def test_reports_dead_domains_from_assigned_and_block_base_urls(self):
        self.write(
            "src/all/alive/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://alive.example/path"\n    }\n}\n',
        )
        self.write(
            "src/es/dead/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl {\n            custom("https://dead.example")\n        }\n    }\n    source {\n        baseUrl {\n            mirrors(\n                "https://mirror-ok.example",\n                "https://mirror-dead.example",\n            )\n        }\n    }\n}\n',
        )

        status, output = self.run_check({"dead.example", "mirror-dead.example"})

        self.assertEqual(status, 1)
        self.assertIn(
            "src/es/dead/build.gradle.kts: dead.example (https://dead.example)",
            output,
        )
        self.assertIn(
            "src/es/dead/build.gradle.kts: mirror-dead.example (https://mirror-dead.example)",
            output,
        )
        self.assertNotIn("alive.example (", output)
        self.assertNotIn("mirror-ok.example (", output)
        self.assertIn("Checked 4 baseUrl URLs (4 unique domains).", output)
        self.assertIn("Dead baseUrl domains (2):", output)

    def test_all_domains_resolve_returns_zero(self):
        self.write(
            "src/en/live/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl {\n            custom("https://live.example")\n        }\n    }\n}\n',
        )

        status, output = self.run_check(set())

        self.assertEqual(status, 0)
        self.assertIn("Checked 1 baseUrl URLs (1 unique domains).", output)
        self.assertIn("All baseUrl domains resolve.", output)

    def test_ignores_empty_urls_and_resolves_each_unique_host_once(self):
        self.write(
            "src/all/empty/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = ""\n    }\n}\n',
        )
        self.write(
            "src/all/first/build.gradle.kts",
            'yuzono {\n    baseVersionCode = 10\n    source {\n        baseUrl = "https://shared.example"\n    }\n}\n',
        )
        self.write(
            "src/all/second/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl {\n            custom("https://shared.example/other")\n        }\n    }\n}\n',
        )

        status, output = self.run_check(set())

        self.assertEqual(status, 0)
        self.assertEqual(sorted(self.queried), ["shared.example"])
        self.assertIn("Checked 2 baseUrl URLs (1 unique domains).", output)

    def test_temporary_dns_failure_is_not_reported_as_dead_domain(self):
        self.write(
            "src/en/temporary/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl {\n            custom("https://temporary.example")\n        }\n    }\n}\n',
        )

        def resolver(host, port, *args, **kwargs):
            self.queried.append(host)
            raise socket.gaierror(socket.EAI_AGAIN, "Temporary failure in name resolution")

        output = io.StringIO()
        with mock.patch("socket.getaddrinfo", side_effect=resolver):
            with contextlib.redirect_stdout(output):
                status = MODULE.main(["--root", str(self.root)])

        self.assertEqual(status, 1)
        self.assertNotIn("Dead baseUrl domains", output.getvalue())
        self.assertIn("DNS lookup errors (1):", output.getvalue())
        self.assertIn(
            "src/en/temporary/build.gradle.kts: temporary.example (https://temporary.example)",
            output.getvalue(),
        )
        self.assertEqual(len(self.queried), 2)


if __name__ == "__main__":
    unittest.main()
