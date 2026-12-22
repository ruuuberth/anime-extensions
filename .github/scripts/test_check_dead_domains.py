import contextlib
import importlib.util
import io
import json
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


class CheckDeadDomainsReviewTest(unittest.TestCase):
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

    def run_check(self, dead_hosts=(), extra_args=()):
        output = io.StringIO()
        with mock.patch(
            "socket.getaddrinfo", side_effect=self.resolver(set(dead_hosts))
        ):
            with contextlib.redirect_stdout(output):
                status = MODULE.main(["--root", str(self.root), *extra_args])
        return status, output.getvalue()

    def test_ignores_urls_inside_line_and_block_comments(self):
        self.write(
            "src/en/comments/build.gradle.kts",
            "yuzono {\n"
            '    // baseUrl = "https://line-comment.example"\n'
            "    /*\n"
            "    source {\n"
            "        baseUrl {\n"
            '            custom("https://block-comment.example")\n'
            "        }\n"
            "    }\n"
            "    */\n"
            "    source {\n"
            '        lang = "en"\n'
            '        baseUrl = "https://active.example"\n'
            "    }\n"
            "}\n",
        )

        status, output = self.run_check()

        self.assertEqual(status, 0)
        self.assertEqual(self.queried, ["active.example"])
        self.assertIn("Checked 1 baseUrl URLs (1 unique domains).", output)
        self.assertNotIn("comment.example", output)

    def test_empty_root_reports_failure(self):
        status, output = self.run_check()

        self.assertEqual(status, 1)
        self.assertIn("No extension modules found", output)

    def test_malformed_url_is_reported_and_scanning_continues(self):
        self.write(
            "src/en/broken/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://[broken"\n    }\n}\n',
        )
        self.write(
            "src/en/dead/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://dead.example"\n    }\n}\n',
        )
        self.write(
            "src/en/alive/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://alive.example"\n    }\n}\n',
        )

        status, output = self.run_check({"dead.example"})

        self.assertEqual(status, 1)
        self.assertIn("Invalid baseUrl URLs (1):", output)
        self.assertIn("src/en/broken/build.gradle.kts: https://[broken", output)
        self.assertIn(
            "src/en/dead/build.gradle.kts: dead.example (https://dead.example)", output
        )
        self.assertEqual(sorted(self.queried), ["alive.example", "dead.example"])
        self.assertIn("Checked 2 baseUrl URLs (2 unique domains).", output)

    def test_dead_domain_count_uses_unique_hosts_and_lists_all_files(self):
        for module in ("first", "second"):
            self.write(
                f"src/en/{module}/build.gradle.kts",
                'yuzono {\n    source {\n        baseUrl = "https://dead.example"\n    }\n}\n',
            )

        status, output = self.run_check({"dead.example"})

        self.assertEqual(status, 1)
        self.assertIn("Dead baseUrl domains (1):", output)
        self.assertIn(
            "src/en/first/build.gradle.kts: dead.example (https://dead.example)", output
        )
        self.assertIn(
            "src/en/second/build.gradle.kts: dead.example (https://dead.example)", output
        )

    def test_matching_published_index_passes(self):
        self.write(
            "src/en/demo/build.gradle.kts",
            "yuzono {\n"
            '    name = "Demo"\n'
            "    source {\n"
            '        lang = "en"\n'
            '        baseUrl = "https://demo.example"\n'
            "    }\n"
            "    source {\n"
            '        name = "Labeled"\n'
            '        lang = "es"\n'
            "        id = 123456789L\n"
            "        baseUrl {\n"
            "            mirrors(\n"
            '                "Primary" to "https://primary.example",\n'
            '                "Backup" to "https://backup.example",\n'
            "            )\n"
            "        }\n"
            "    }\n"
            "}\n",
        )
        self.write(
            "index.min.json",
            json.dumps(
                [
                    {
                        "name": "Aniyomi: Demo",
                        "pkg": "eu.kanade.tachiyomi.animeextension.en.demo",
                        "sources": [
                            {
                                "name": "Demo",
                                "lang": "en",
                                "id": "111",
                                "baseUrl": "https://demo.example",
                            },
                            {
                                "name": "Labeled",
                                "lang": "es",
                                "id": "123456789",
                                "baseUrl": "https://primary.example",
                            },
                        ],
                    }
                ]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 0)
        self.assertIn("Published index matches source modules.", output)
        self.assertEqual(
            sorted(self.queried),
            ["backup.example", "demo.example", "primary.example"],
        )

    def test_reports_missing_and_extra_modules_in_published_index(self):
        self.write(
            "src/en/present/build.gradle.kts",
            "yuzono {\n"
            '    name = "Present"\n'
            "    source {\n"
            '        lang = "en"\n'
            '        baseUrl = "https://present.example"\n'
            "    }\n"
            "}\n",
        )
        self.write(
            "index.min.json",
            json.dumps(
                [
                    {
                        "name": "Aniyomi: Absent",
                        "pkg": "eu.kanade.tachiyomi.animeextension.en.absent",
                        "sources": [
                            {
                                "name": "Absent",
                                "lang": "en",
                                "id": "1",
                                "baseUrl": "https://absent.example",
                            }
                        ],
                    }
                ]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn("Index coherence errors (2):", output)
        self.assertIn(
            "src/en/present/build.gradle.kts: module en.present is missing from the published index",
            output,
        )
        self.assertIn("published index contains unknown module en.absent", output)

    def test_reports_source_count_mismatch_against_published_index(self):
        self.write(
            "src/en/demo/build.gradle.kts",
            "yuzono {\n"
            '    name = "Demo"\n'
            "    source {\n"
            '        name = "One"\n'
            '        lang = "en"\n'
            '        baseUrl = "https://one.example"\n'
            "    }\n"
            "    source {\n"
            '        name = "Two"\n'
            '        lang = "en"\n'
            '        baseUrl = "https://two.example"\n'
            "    }\n"
            "}\n",
        )
        self.write(
            "index.min.json",
            json.dumps(
                [
                    {
                        "name": "Aniyomi: Demo",
                        "pkg": "eu.kanade.tachiyomi.animeextension.en.demo",
                        "sources": [
                            {
                                "name": "One",
                                "lang": "en",
                                "id": "1",
                                "baseUrl": "https://one.example",
                            }
                        ],
                    }
                ]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn(
            "source count is 2 in source but 1 in the published index", output
        )

    def test_reports_source_order_mismatch_against_published_index(self):
        self.write(
            "src/en/demo/build.gradle.kts",
            "yuzono {\n"
            '    name = "Demo"\n'
            "    source {\n"
            '        name = "One"\n'
            '        lang = "en"\n'
            '        baseUrl = "https://shared.example"\n'
            "    }\n"
            "    source {\n"
            '        name = "Two"\n'
            '        lang = "en"\n'
            '        baseUrl = "https://shared.example"\n'
            "    }\n"
            "}\n",
        )
        self.write(
            "index.min.json",
            json.dumps(
                [
                    {
                        "name": "Aniyomi: Demo",
                        "pkg": "eu.kanade.tachiyomi.animeextension.en.demo",
                        "sources": [
                            {
                                "name": "Two",
                                "lang": "en",
                                "id": "1",
                                "baseUrl": "https://shared.example",
                            },
                            {
                                "name": "One",
                                "lang": "en",
                                "id": "2",
                                "baseUrl": "https://shared.example",
                            },
                        ],
                    }
                ]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn(
            "source 1 name is 'One' in source but 'Two' in the published index", output
        )
        self.assertIn(
            "source 2 name is 'Two' in source but 'One' in the published index", output
        )

    def test_reports_source_metadata_mismatch_against_published_index(self):
        self.write(
            "src/en/demo/build.gradle.kts",
            "yuzono {\n"
            '    name = "Demo"\n'
            "    source {\n"
            '        name = "Source"\n'
            '        lang = "en"\n'
            "        id = 42L\n"
            '        baseUrl = "https://new.example"\n'
            "    }\n"
            "}\n",
        )
        self.write(
            "index.min.json",
            json.dumps(
                [
                    {
                        "name": "Aniyomi: Old Demo",
                        "pkg": "eu.kanade.tachiyomi.animeextension.en.demo",
                        "sources": [
                            {
                                "name": "Old Source",
                                "lang": "es",
                                "id": "43",
                                "baseUrl": "https://old.example",
                            }
                        ],
                    }
                ]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn(
            "extension name is 'Aniyomi: Demo' in source but 'Aniyomi: Old Demo' in the published index",
            output,
        )
        self.assertIn(
            "source 1 name is 'Source' in source but 'Old Source' in the published index",
            output,
        )
        self.assertIn(
            "source 1 lang is 'en' in source but 'es' in the published index", output
        )
        self.assertIn(
            "source 1 baseUrl is 'https://new.example' in source but 'https://old.example' in the published index",
            output,
        )
        self.assertIn(
            "source 1 id is 42 in source but 43 in the published index", output
        )

    def test_non_static_source_declaration_reports_parse_error(self):
        self.write(
            "src/en/dynamic/build.gradle.kts",
            "yuzono {\n"
            '    name = "Dynamic"\n'
            '    listOf("main").forEach {\n'
            "        source {\n"
            "            name = it\n"
            '            lang = "en"\n'
            '            baseUrl = "https://dynamic.example"\n'
            "        }\n"
            "    }\n"
            "}\n",
        )

        status, output = self.run_check()

        self.assertEqual(status, 1)
        self.assertIn("Source parse errors (1):", output)
        self.assertIn("src/en/dynamic/build.gradle.kts", output)
        self.assertIn("non-static source", output)

    def test_non_static_base_url_declarations_report_parse_errors(self):
        self.write(
            "src/en/variable/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = dynamicUrl\n    }\n}\n',
        )
        self.write(
            "src/en/template/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://$host.example"\n    }\n}\n',
        )

        status, output = self.run_check()

        self.assertEqual(status, 1)
        self.assertIn("Source parse errors (2):", output)
        self.assertIn("src/en/variable/build.gradle.kts", output)
        self.assertIn("src/en/template/build.gradle.kts", output)
        self.assertIn("static string", output)

    def test_missing_published_index_fails_clearly(self):
        self.write(
            "src/en/live/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://live.example"\n    }\n}\n',
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "missing.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn("Index coherence errors (1):", output)
        self.assertIn("cannot read published index", output)
        self.assertIn("missing.json", output)

    def test_invalid_published_index_json_fails_clearly(self):
        self.write(
            "src/en/live/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://live.example"\n    }\n}\n',
        )
        self.write("index.min.json", "{not json")

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn("Index coherence errors (1):", output)
        self.assertIn("invalid JSON in published index", output)

    def test_published_index_must_be_a_list(self):
        self.write(
            "src/en/live/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://live.example"\n    }\n}\n',
        )
        self.write("index.min.json", "{}")

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn("must contain a list of extensions", output)

    def test_malformed_published_index_entry_fails_clearly(self):
        self.write(
            "src/en/live/build.gradle.kts",
            'yuzono {\n    source {\n        baseUrl = "https://live.example"\n    }\n}\n',
        )
        self.write(
            "index.min.json",
            json.dumps(
                [{"pkg": "eu.kanade.tachiyomi.animeextension.en.live"}]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn("Index coherence errors (1):", output)
        self.assertIn("entry 1", output)

    def test_reports_module_without_name_against_published_index(self):
        self.write(
            "src/en/nameless/build.gradle.kts",
            "yuzono {\n"
            "    source {\n"
            '        name = "Source"\n'
            '        lang = "en"\n'
            '        baseUrl = "https://nameless.example"\n'
            "    }\n"
            "}\n",
        )
        self.write(
            "index.min.json",
            json.dumps(
                [
                    {
                        "name": "Aniyomi: Nameless",
                        "pkg": "eu.kanade.tachiyomi.animeextension.en.nameless",
                        "sources": [
                            {
                                "name": "Source",
                                "lang": "en",
                                "id": "1",
                                "baseUrl": "https://nameless.example",
                            }
                        ],
                    }
                ]
            ),
        )

        status, output = self.run_check(
            extra_args=("--index", str(self.root / "index.min.json"))
        )

        self.assertEqual(status, 1)
        self.assertIn("Index coherence errors (1):", output)
        self.assertIn("module en.nameless does not define a name", output)
        self.assertNotIn("Aniyomi: None", output)


if __name__ == "__main__":
    unittest.main()
