"""Publishes Mineheim and Mineheim Core to CurseForge.

Uses only the Python standard library. Reads these environment variables:

  CURSEFORGE_PROJECT_ID       CurseForge project id of the pack
  CURSEFORGE_CORE_PROJECT_ID  CurseForge project id of Mineheim Core
  CF_API_KEY                  legacy CurseForge API key (uploads and game versions)
  CURSEFORGE_CORE_API_KEY     CurseForge Core API key (reads and polling)
  VERSION, MINECRAFT          pack version and Minecraft version
  NOTES                       changelog file (default notes.md)
  CORE_UPLOAD                 yes on the first run of a tag, else empty
  CORE_FILE                   on a later run: the id of the core file an earlier run uploaded,
                              or "new" when none did

Commands:

  check-config   fail unless both project ids or neither are set
  prepare        refuse a listed pack version, upload Mineheim Core if needed, wait for
                 approval, and export the CurseForge pack against that file id
  upload-pack    upload the exported CurseForge pack

Usage: python3 scripts/curseforge.py check-config|prepare|upload-pack
"""

import argparse
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

CORE_API = "https://api.curseforge.com/v1"
UPLOAD_API = "https://minecraft.curseforge.com/api"
POLL_SECONDS = 60
TIMEOUT_SECONDS = 40 * 60
FILE_STATUS = {
    1: "processing",
    2: "changes required",
    3: "initial processing",
    4: "approved",
    5: "deleted",
    6: "rejected",
    7: "malware detected",
    8: "quarantined",
}


class ReleaseError(Exception):
    pass


class NotFound(ReleaseError):
    pass


def normalize_name(name):
    # CurseForge stores the "+" of an uploaded file name as "-".
    return name.replace("+", "-")


class Gateway:
    """The two CurseForge HTTP APIs, with an injectable opener for tests."""

    def __init__(self, read_key, write_key, opener=urllib.request.urlopen, timeout=30):
        self.read_key = read_key
        self.write_key = write_key
        self.opener = opener
        self.timeout = timeout

    def _require_read(self):
        if not self.read_key:
            raise ReleaseError(
                "CURSEFORGE_CORE_API_KEY is not set, so this run cannot read CurseForge. Add the repository secret."
            )

    def _require_write(self):
        if not self.write_key:
            raise ReleaseError(
                "CF_API_KEY is not set, so this run cannot upload to CurseForge. Add the repository secret."
            )

    def _json(self, request, description):
        try:
            with self.opener(request, timeout=self.timeout) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            kind = NotFound if error.code == 404 else ReleaseError
            raise kind(f"Could not read {description} from CurseForge: HTTP {error.code}.") from None
        except urllib.error.URLError as error:
            raise ReleaseError(f"Could not read {description} from CurseForge: {error.reason}.") from None
        except (OSError, ValueError) as error:
            raise ReleaseError(f"Could not read {description} from CurseForge: {error}.") from None

    def core_get(self, path):
        self._require_read()
        request = urllib.request.Request(
            f"{CORE_API}/{path}",
            headers={"x-api-key": self.read_key, "Accept": "application/json"},
        )
        return self._json(request, path)

    def legacy_get(self, path):
        self._require_write()
        request = urllib.request.Request(
            f"{UPLOAD_API}/{path}",
            headers={"X-Api-Token": self.write_key, "Accept": "application/json"},
        )
        return self._json(request, path)

    def upload_file(self, project_id, file_path, metadata):
        self._require_write()
        file_path = Path(file_path)
        if not file_path.is_file():
            raise ReleaseError(f"Missing {file_path}; build the packs first.")
        boundary = "----mineheim" + uuid.uuid4().hex
        parts = [
            f'--{boundary}\r\nContent-Disposition: form-data; name="metadata"\r\n\r\n'.encode(),
            json.dumps(metadata).encode("utf-8"),
            b"\r\n",
            (
                f'--{boundary}\r\nContent-Disposition: form-data; name="file"; '
                f'filename="{file_path.name}"\r\nContent-Type: application/octet-stream\r\n\r\n'
            ).encode(),
            file_path.read_bytes(),
            b"\r\n",
            f"--{boundary}--\r\n".encode(),
        ]
        request = urllib.request.Request(
            f"{UPLOAD_API}/projects/{project_id}/upload-file",
            data=b"".join(parts),
            headers={
                "X-Api-Token": self.write_key,
                "Content-Type": f"multipart/form-data; boundary={boundary}",
                "Accept": "application/json",
            },
            method="POST",
        )
        return self._json(request, f"projects/{project_id}/upload-file")


def check_config(env):
    pack = env.get("CURSEFORGE_PROJECT_ID", "").strip()
    core = env.get("CURSEFORGE_CORE_PROJECT_ID", "").strip()
    if bool(pack) != bool(core):
        raise ReleaseError(
            "Set both CURSEFORGE_PROJECT_ID and CURSEFORGE_CORE_PROJECT_ID, or neither; exactly one is set."
        )
    if pack and (not pack.isdigit() or not core.isdigit()):
        raise ReleaseError("CURSEFORGE_PROJECT_ID and CURSEFORGE_CORE_PROJECT_ID must be numeric project ids.")
    if not pack:
        print("CurseForge publishing is off: neither project id is set.")
        return False
    return True


def require_config(env):
    if not check_config(env):
        raise ReleaseError("CURSEFORGE_PROJECT_ID and CURSEFORGE_CORE_PROJECT_ID are not set.")
    return env["CURSEFORGE_PROJECT_ID"].strip(), env["CURSEFORGE_CORE_PROJECT_ID"].strip()


def list_files(gateway, project_id):
    listed, index = [], 0
    while True:
        page = gateway.core_get(f"mods/{project_id}/files?index={index}&pageSize=50")
        if not isinstance(page, dict) or not isinstance(page.get("data"), list):
            raise ReleaseError(f"Unexpected file list response for CurseForge project {project_id}.")
        pagination = page.get("pagination")
        if not isinstance(pagination, dict) or not isinstance(pagination.get("totalCount"), int):
            raise ReleaseError(f"Unexpected pagination response for CurseForge project {project_id}.")
        files = page["data"]
        for item in files:
            if not isinstance(item, dict) or "id" not in item or "fileName" not in item:
                raise ReleaseError(f"Unexpected file entry for CurseForge project {project_id}.")
        listed += files
        index += len(files)
        if not files or index >= pagination["totalCount"]:
            break
    return listed


def find_file(files, name):
    wanted = normalize_name(name)
    for item in files:
        if normalize_name(item["fileName"]) == wanted:
            return item
    return None


def refuse_listed_version(gateway, pack_project_id, version):
    uploads = {normalize_name(f"Mineheim-{version}-curseforge.zip")}
    listed = list_files(gateway, pack_project_id)
    if not listed:
        response = gateway.core_get(f"mods/{pack_project_id}")
        data = response.get("data") if isinstance(response, dict) else None
        status = data.get("status") if isinstance(data, dict) else None
        if status not in (1, 4):
            raise ReleaseError(
                f"The Core API lists no files for CurseForge project {pack_project_id}, but the project has "
                f"status {status}, neither new (1) nor approved (4), and the API hides the files of an unapproved project."
            )
    held = sorted({item["fileName"] for item in listed if normalize_name(item["fileName"]) in uploads})
    if held:
        raise ReleaseError(
            f"CurseForge project {pack_project_id} already lists {', '.join(held)}, "
            f"so version {version} is not uploaded again."
        )
    print(f"CurseForge project {pack_project_id} does not list version {version}.")


def get_game_versions(gateway, minecraft):
    version_types = gateway.legacy_get("game/version-types")
    versions = gateway.legacy_get("game/versions")
    if not isinstance(version_types, list) or not isinstance(versions, list):
        raise ReleaseError("Unexpected game version response from the CurseForge API.")
    slugs = {str(item.get("id")): item.get("slug", "") for item in version_types if isinstance(item, dict)}
    ids = []
    for version in versions:
        if not isinstance(version, dict):
            raise ReleaseError("Unexpected game version entry from the CurseForge API.")
        slug = slugs.get(str(version.get("gameVersionTypeID")), "")
        if (slug.startswith("minecraft-") and version.get("name") == minecraft) or (
            slug == "modloader" and version.get("name") == "Fabric"
        ):
            ids.append(version.get("id"))
    if len(ids) != 2:
        raise ReleaseError(
            f"Expected 2 CurseForge game versions for Minecraft {minecraft} and Fabric; found {ids}."
        )
    return ids


def build_metadata(display_name, game_versions, notes):
    return {
        "changelog": notes,
        "changelogType": "markdown",
        "displayName": display_name,
        "gameVersions": game_versions,
        "releaseType": "release",
    }


def ensure_core_file(gateway, core_project_id, version, jar_path, notes, minecraft, may_upload=True, known=""):
    jar_path = Path(jar_path)
    if not jar_path.is_file():
        raise ReleaseError(f"Missing {jar_path}; build the packs first.")
    listed = find_file(list_files(gateway, core_project_id), jar_path.name)
    if listed is not None:
        file_id = listed["id"]
        print(f"CurseForge project {core_project_id} already lists {listed['fileName']} as file {file_id}.")
        return file_id
    if known.isdigit():
        print(f"Using file {known}, which an earlier run uploaded.")
        return int(known)
    # The API hides a file that is still in review, and CurseForge forbids uploading it twice.
    if not may_upload and known != "new":
        raise ReleaseError(
            f"CurseForge does not list {jar_path.name}, but an earlier run may have uploaded it. Run this workflow "
            f"on the tag with core_file set to that file's id, or to new when nothing was uploaded."
        )
    game_versions = get_game_versions(gateway, minecraft)
    metadata = build_metadata(f"Mineheim Core {version}", game_versions, notes)
    response = gateway.upload_file(core_project_id, jar_path, metadata)
    file_id = response.get("id") if isinstance(response, dict) else None
    if not file_id:
        listed = find_file(list_files(gateway, core_project_id), jar_path.name)
        if listed is None:
            raise ReleaseError(
                f"CurseForge project {core_project_id} did not list {jar_path.name} after upload."
            )
        file_id = listed["id"]
    print(f"Uploaded {jar_path.name} to CurseForge project {core_project_id} as file {file_id}.")
    return file_id


def wait_for_approval(gateway, core_project_id, file_id, sleep=time.sleep, clock=time.monotonic):
    deadline = clock() + TIMEOUT_SECONDS
    while True:
        try:
            response = gateway.core_get(f"mods/{core_project_id}/files/{file_id}")
        except NotFound:
            status = 1  # hidden while it is in review
        else:
            data = response.get("data") if isinstance(response, dict) else None
            if not isinstance(data, dict) or "fileStatus" not in data:
                raise ReleaseError(
                    f"CurseForge Core API returned no fileStatus for file {file_id} on project {core_project_id}."
                )
            status = data["fileStatus"]
        if status == 4:
            print(f"CurseForge file {file_id} is approved.")
            return
        if status in (1, 3):
            remaining = deadline - clock()
            if remaining <= 0:
                raise ReleaseError(
                    f"CurseForge file {file_id} on project {core_project_id} was not approved "
                    f"within 40 minutes. Once it is, run this workflow on the tag with core_file set to {file_id}."
                )
            sleep(min(POLL_SECONDS, remaining))
            continue
        label = FILE_STATUS.get(status, "unknown")
        raise ReleaseError(
            f"CurseForge file {file_id} on project {core_project_id} is not approved (fileStatus 4): "
            f"fileStatus {status} ({label}). Check the file on CurseForge and rerun the workflow once it is approved."
        )


def run_export(core_project_id, core_file_id, version):
    root = Path(__file__).resolve().parent.parent
    env = {
        key: value
        for key, value in os.environ.items()
        if key not in ("CF_API_KEY", "CURSEFORGE_CORE_API_KEY")
    }
    env["CORE_PROJECT_ID"] = str(core_project_id)
    env["CORE_FILE_ID"] = str(core_file_id)
    result = subprocess.run([str(root / "scripts" / "export-curseforge.sh")], cwd=root, env=env)
    if result.returncode != 0:
        raise ReleaseError(
            f"Could not export the CurseForge pack (scripts/export-curseforge.sh exited {result.returncode})."
        )


def prepare(gateway, pack_project_id, core_project_id, version, minecraft, notes, jar_path,
            export_pack=run_export, sleep=time.sleep, clock=time.monotonic, may_upload=True, known=""):
    refuse_listed_version(gateway, pack_project_id, version)
    file_id = ensure_core_file(
        gateway, core_project_id, version, jar_path, notes, minecraft, may_upload=may_upload, known=known
    )
    wait_for_approval(gateway, core_project_id, file_id, sleep=sleep, clock=clock)
    export_pack(core_project_id, file_id, version)
    return file_id


def upload_pack(gateway, pack_project_id, version, minecraft, notes, zip_path):
    zip_path = Path(zip_path)
    if not zip_path.is_file():
        raise ReleaseError(f"Missing {zip_path}; export the CurseForge pack first.")
    game_versions = get_game_versions(gateway, minecraft)
    metadata = build_metadata(f"Mineheim {version}", game_versions, notes)
    gateway.upload_file(pack_project_id, zip_path, metadata)
    print(f"Uploaded {zip_path.name} to CurseForge project {pack_project_id}.")


def read_notes(path):
    try:
        return Path(path).read_text(encoding="utf-8")
    except OSError as error:
        raise ReleaseError(f"Could not read changelog {path}: {error}.") from None


def required_env(env, name):
    value = env.get(name, "").strip()
    if not value:
        raise ReleaseError(f"{name} is not set.")
    return value


def main(argv=None):
    parser = argparse.ArgumentParser(description="Publish Mineheim to CurseForge.")
    parser.add_argument("command", choices=["check-config", "prepare", "upload-pack"])
    args = parser.parse_args(argv)
    env = os.environ
    root = Path(__file__).resolve().parent.parent
    try:
        if args.command == "check-config":
            check_config(env)
            return 0
        pack_project_id, core_project_id = require_config(env)
        gateway = Gateway(env.get("CURSEFORGE_CORE_API_KEY", ""), env.get("CF_API_KEY", ""))
        version = required_env(env, "VERSION")
        minecraft = required_env(env, "MINECRAFT")
        notes = read_notes(root / env.get("NOTES", "notes.md"))
        if args.command == "prepare":
            prepare(
                gateway,
                pack_project_id,
                core_project_id,
                version,
                minecraft,
                notes,
                root / "build" / "dist" / f"mineheim-core-{version}.jar",
                may_upload=env.get("CORE_UPLOAD", "") == "yes",
                known=env.get("CORE_FILE", "").strip(),
            )
        else:
            upload_pack(
                gateway,
                pack_project_id,
                version,
                minecraft,
                notes,
                root / "build" / "dist" / f"Mineheim-{version}-curseforge.zip",
            )
    except ReleaseError as error:
        print(f"::error::{error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
