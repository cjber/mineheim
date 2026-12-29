"""Unit tests for scripts/curseforge.py, with a fake HTTP layer and no network."""

import io
import json
import tempfile
import unittest
import urllib.error
from pathlib import Path

from curseforge import Gateway, ReleaseError, check_config, prepare, upload_pack

VERSION_TYPES = [
    {"id": 1, "slug": "minecraft-java"},
    {"id": 2, "slug": "modloader"},
]
VERSIONS = [
    {"id": 10, "gameVersionTypeID": 1, "name": "26.1.2"},
    {"id": 20, "gameVersionTypeID": 2, "name": "Fabric"},
]


class FakeHTTP:
    def __init__(self, handler):
        self.handler = handler
        self.requests = []

    def __call__(self, request, timeout=30):
        self.requests.append(request)
        result = self.handler(request)
        if isinstance(result, Exception):
            raise result
        if isinstance(result, io.BytesIO):
            return result
        if isinstance(result, (dict, list)):
            return io.BytesIO(json.dumps(result).encode("utf-8"))
        if isinstance(result, bytes):
            return io.BytesIO(result)
        raise AssertionError(f"Unexpected fake response: {result!r}")


def gateway_for(handler):
    http = FakeHTTP(handler)
    gateway = Gateway("read-secret", "write-secret", opener=http)
    return gateway, http


def pack_page(files=()):
    return {"data": list(files), "pagination": {"totalCount": len(files)}}


def upload_requests(http):
    return [r for r in http.requests if r.get_method() == "POST"]


class PrepareTests(unittest.TestCase):
    def jar(self, directory):
        path = Path(directory) / "mineheim-core-1.3.0.jar"
        path.write_bytes(b"core jar")
        return path

    def test_fresh_upload(self):
        uploads = []

        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url == "https://api.curseforge.com/v1/mods/200/files?index=0&pageSize=50":
                return pack_page()
            if url == "https://minecraft.curseforge.com/api/game/version-types":
                return VERSION_TYPES
            if url == "https://minecraft.curseforge.com/api/game/versions":
                return VERSIONS
            if url == "https://minecraft.curseforge.com/api/projects/200/upload-file":
                uploads.append(request)
                return {"id": 777}
            if url == "https://api.curseforge.com/v1/mods/200/files/777":
                return {"data": {"id": 777, "fileName": "mineheim-core-1.3.0.jar", "fileStatus": 4}}
            raise AssertionError(url)

        gateway, http = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            file_id = prepare(
                gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                self.jar(directory),
                export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                sleep=lambda _: self.fail("should not sleep"),
            )
        self.assertEqual(file_id, 777)
        self.assertEqual(exported, [("200", 777, "1.3.0")])
        self.assertEqual(len(uploads), 1)
        body = uploads[0].data
        self.assertIn(b'"displayName": "Mineheim Core 1.3.0"', body)
        self.assertIn(b'"gameVersions": [10, 20]', body)
        self.assertIn(b'"releaseType": "release"', body)
        self.assertIn(b'filename="mineheim-core-1.3.0.jar"', body)
        self.assertEqual(uploads[0].get_header("X-api-token"), "write-secret")

    def test_already_listed_core_file(self):
        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url == "https://api.curseforge.com/v1/mods/200/files?index=0&pageSize=50":
                return pack_page([{"id": 555, "fileName": "mineheim-core-1.3.0.jar"}])
            if url == "https://api.curseforge.com/v1/mods/200/files/555":
                return {"data": {"id": 555, "fileName": "mineheim-core-1.3.0.jar", "fileStatus": 4}}
            raise AssertionError(url)

        gateway, http = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            file_id = prepare(
                gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                self.jar(directory),
                export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                sleep=lambda _: self.fail("should not sleep"),
            )
        self.assertEqual(file_id, 555)
        self.assertEqual(exported, [("200", 555, "1.3.0")])
        self.assertEqual(upload_requests(http), [])
        self.assertFalse(any("/api/game/" in request.full_url for request in http.requests))

    def test_waiting_then_approved(self):
        statuses = iter([1, 3, 4])
        now = [0.0]
        sleeps = []

        def clock():
            return now[0]

        def sleep(seconds):
            sleeps.append(seconds)
            now[0] += seconds

        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url == "https://api.curseforge.com/v1/mods/200/files?index=0&pageSize=50":
                return pack_page()
            if url == "https://minecraft.curseforge.com/api/game/version-types":
                return VERSION_TYPES
            if url == "https://minecraft.curseforge.com/api/game/versions":
                return VERSIONS
            if url == "https://minecraft.curseforge.com/api/projects/200/upload-file":
                return {"id": 777}
            if url == "https://api.curseforge.com/v1/mods/200/files/777":
                return {"data": {"id": 777, "fileStatus": next(statuses)}}
            raise AssertionError(url)

        gateway, _ = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            file_id = prepare(
                gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                self.jar(directory),
                export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                sleep=sleep,
                clock=clock,
            )
        self.assertEqual(file_id, 777)
        self.assertEqual(sleeps, [60, 60])
        self.assertEqual(exported, [("200", 777, "1.3.0")])

    def test_rejected(self):
        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url == "https://api.curseforge.com/v1/mods/200/files?index=0&pageSize=50":
                return pack_page()
            if url == "https://minecraft.curseforge.com/api/game/version-types":
                return VERSION_TYPES
            if url == "https://minecraft.curseforge.com/api/game/versions":
                return VERSIONS
            if url == "https://minecraft.curseforge.com/api/projects/200/upload-file":
                return {"id": 777}
            if url == "https://api.curseforge.com/v1/mods/200/files/777":
                return {"data": {"id": 777, "fileStatus": 5}}
            raise AssertionError(url)

        gateway, _ = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ReleaseError) as caught:
                prepare(
                    gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                    self.jar(directory),
                    export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                )
        message = str(caught.exception)
        self.assertIn("rejected", message)
        self.assertEqual(exported, [])

    def test_timeout(self):
        now = [0.0]
        sleeps = []

        def clock():
            return now[0]

        def sleep(seconds):
            sleeps.append(seconds)
            now[0] += seconds

        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url == "https://api.curseforge.com/v1/mods/200/files?index=0&pageSize=50":
                return pack_page()
            if url == "https://minecraft.curseforge.com/api/game/version-types":
                return VERSION_TYPES
            if url == "https://minecraft.curseforge.com/api/game/versions":
                return VERSIONS
            if url == "https://minecraft.curseforge.com/api/projects/200/upload-file":
                return {"id": 777}
            if url == "https://api.curseforge.com/v1/mods/200/files/777":
                return {"data": {"id": 777, "fileStatus": 1}}
            raise AssertionError(url)

        gateway, _ = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ReleaseError) as caught:
                prepare(
                    gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                    self.jar(directory),
                    export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                    sleep=sleep,
                    clock=clock,
                )
        message = str(caught.exception)
        self.assertIn("40 minutes", message)
        self.assertIn("Once it is, run this workflow on the tag", message)
        self.assertEqual(now[0], 2400)
        self.assertEqual(len(sleeps), 40)
        self.assertEqual(exported, [])

    def test_first_run_waits_for_a_hidden_file(self):
        looks = iter([None, 18, 19, 4])

        def file_777():
            status = next(looks)
            if status is None:
                return urllib.error.HTTPError("", 404, "", {}, io.BytesIO(b""))
            return {"data": {"id": 777, "fileStatus": status}}

        self.assertEqual(self.run_once([], file_777, may_upload=True), (777, 1))

    def test_later_run_never_uploads_twice(self):
        with self.assertRaises(ReleaseError):
            self.run_once([], lambda: self.fail("nothing to wait for"), may_upload=False)
        listed = [{"id": 777, "fileName": "mineheim-core-1.3.0.jar"}]
        approved = {"data": {"id": 777, "fileStatus": 4}}
        self.assertEqual(self.run_once(listed, lambda: approved, may_upload=False), (777, 0))

    def test_later_run_ignores_the_core_of_another_version(self):
        with self.assertRaises(ReleaseError):
            self.run_once(
                [{"id": 555, "fileName": "mineheim-core-1.2.0.jar"}],
                lambda: self.fail("nothing to wait for"),
                may_upload=False,
            )

    def run_once(self, core_files, file_777, may_upload):
        """Runs prepare and returns the core file's id and the number of uploads."""

        def handler(request):
            url = request.full_url
            if url.startswith("https://api.curseforge.com/v1/mods/100/files?"):
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url.startswith("https://api.curseforge.com/v1/mods/200/files?"):
                return pack_page(core_files)
            if url.endswith("/game/version-types"):
                return VERSION_TYPES
            if url.endswith("/game/versions"):
                return VERSIONS
            if url.endswith("/projects/200/upload-file"):
                return {"id": 777}
            if url == "https://api.curseforge.com/v1/mods/200/files/777":
                return file_777()
            raise AssertionError(url)

        gateway, http = gateway_for(handler)
        with tempfile.TemporaryDirectory() as directory:
            file_id = prepare(
                gateway, "100", "200", "1.3.0", "26.1.2", "release notes", self.jar(directory),
                export_pack=lambda *_: None, sleep=lambda _: None, may_upload=may_upload,
            )
        return file_id, len(upload_requests(http))

    def test_a_refusal_is_told_without_the_key(self):
        answer = io.BytesIO(b"bad token read-secret")
        gateway, _ = gateway_for(lambda _: urllib.error.HTTPError("", 403, "", {}, answer))
        with self.assertRaises(ReleaseError) as caught:
            gateway.core_get("mods/100")
        self.assertIn("HTTP 403 for mods/100. bad token ***", str(caught.exception))

    def test_a_malformed_key_is_not_told(self):
        gateway = Gateway("read\nsecret", "")
        with self.assertRaises(ReleaseError) as caught:
            gateway.core_get("mods/100")
        self.assertNotIn("secret", str(caught.exception))

    def test_unreadable_api(self):
        def handler(request):
            raise urllib.error.URLError("name lookup failed")

        gateway, _ = gateway_for(handler)
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ReleaseError) as caught:
                prepare(
                    gateway, "100", "200", "1.3.0", "26.1.2", "release notes", self.jar(directory),
                )
        message = str(caught.exception)
        self.assertIn("Could not read", message)
        self.assertIn("name lookup failed", message)
        self.assertNotIn("read-secret", message)
        self.assertNotIn("write-secret", message)

    def test_wrong_number_of_game_versions(self):
        uploads = []

        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 1, "fileName": "Mineheim-1.2.0-curseforge.zip"}])
            if url == "https://api.curseforge.com/v1/mods/200/files?index=0&pageSize=50":
                return pack_page()
            if url == "https://minecraft.curseforge.com/api/game/version-types":
                return VERSION_TYPES
            if url == "https://minecraft.curseforge.com/api/game/versions":
                return [{"id": 10, "gameVersionTypeID": 1, "name": "26.1.2"}]
            if url == "https://minecraft.curseforge.com/api/projects/200/upload-file":
                uploads.append(request)
                return {"id": 777}
            raise AssertionError(url)

        gateway, _ = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ReleaseError) as caught:
                prepare(
                    gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                    self.jar(directory),
                    export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                )
        self.assertIn("Expected 2 CurseForge game versions", str(caught.exception))
        self.assertEqual(uploads, [])
        self.assertEqual(exported, [])

    def test_refuses_listed_pack_version(self):
        def handler(request):
            url = request.full_url
            if url == "https://api.curseforge.com/v1/mods/100/files?index=0&pageSize=50":
                return pack_page([{"id": 9, "fileName": "Mineheim-1.3.0-curseforge.zip"}])
            raise AssertionError(url)

        gateway, http = gateway_for(handler)
        exported = []
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ReleaseError) as caught:
                prepare(
                    gateway, "100", "200", "1.3.0", "26.1.2", "release notes",
                    self.jar(directory),
                    export_pack=lambda project, file_id, version: exported.append((project, file_id, version)),
                )
        self.assertIn("already lists", str(caught.exception))
        self.assertEqual(exported, [])
        self.assertEqual(len(http.requests), 1)


class OtherTests(unittest.TestCase):
    def test_later_run_never_uploads_the_pack_twice(self):
        gateway, http = gateway_for(lambda request: self.fail("no request expected"))
        with self.assertRaises(ReleaseError):
            upload_pack(gateway, "100", "1.3.0", "26.1.2", "notes", __file__, may_upload=False)
        self.assertEqual(http.requests, [])

    def test_check_config(self):
        self.assertFalse(check_config({}))
        self.assertTrue(check_config({
            "CURSEFORGE_PROJECT_ID": "100",
            "CURSEFORGE_CORE_PROJECT_ID": "200",
        }))
        for env in (
            {"CURSEFORGE_PROJECT_ID": "100"},
            {"CURSEFORGE_CORE_PROJECT_ID": "200"},
        ):
            with self.subTest(env=env):
                with self.assertRaises(ReleaseError):
                    check_config(env)

    def test_upload_pack(self):
        uploads = []

        def handler(request):
            url = request.full_url
            if url == "https://minecraft.curseforge.com/api/game/version-types":
                return VERSION_TYPES
            if url == "https://minecraft.curseforge.com/api/game/versions":
                return VERSIONS
            if url == "https://minecraft.curseforge.com/api/projects/100/upload-file":
                uploads.append(request)
                return {"id": 999}
            raise AssertionError(url)

        gateway, _ = gateway_for(handler)
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "Mineheim-1.3.0-curseforge.zip"
            path.write_bytes(b"pack zip")
            upload_pack(gateway, "100", "1.3.0", "26.1.2", "release notes", path)
        self.assertEqual(len(uploads), 1)
        body = uploads[0].data
        self.assertIn(b'"displayName": "Mineheim 1.3.0"', body)
        self.assertIn(b'"gameVersions": [10, 20]', body)
        self.assertIn(b'filename="Mineheim-1.3.0-curseforge.zip"', body)


if __name__ == "__main__":
    unittest.main()
