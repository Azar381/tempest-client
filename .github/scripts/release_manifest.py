"""Writes manifest.json, SHA256SUMS.txt and notes.md for a tagged release, after checking that tag, source and JAR agree.

usage: release_manifest.py TAG REPOSITORY PROJECT_DIR JAR OUT_DIR
"""
import hashlib
import json
import re
import shutil
import sys
from datetime import datetime, timezone
from pathlib import Path
from zipfile import ZipFile

tag, repo, project, jar, out = sys.argv[1], sys.argv[2], Path(sys.argv[3]), Path(sys.argv[4]), Path(sys.argv[5])
props = dict(line.split("=", 1) for line in (project / "gradle.properties").read_text().splitlines()
             if "=" in line and not line.startswith("#"))
version = props["mod_version"].strip()
if tag != f"v{version}":
    sys.exit(f"ERROR: tag {tag} does not match mod_version {version}")
with ZipFile(jar) as archive:
    mod = json.loads(archive.read("fabric.mod.json"))
if mod["id"] != "tempestwings" or mod["version"] != version:
    sys.exit(f"ERROR: JAR is {mod['id']} {mod['version']}, expected tempestwings {version}")
if jar.name != f"tempest-client-{version}.jar":
    sys.exit(f"ERROR: unexpected JAR name {jar.name}")

out.mkdir(parents=True, exist_ok=True)
shutil.copy(jar, out / jar.name)
data = jar.read_bytes()
page = f"https://github.com/{repo}/releases/tag/{tag}"
manifest = {
    "schema_version": 1,
    "mod_id": "tempestwings",
    "version": version,
    "channel": "beta" if "-" in version else "stable",
    "minecraft_versions": [props["minecraft_version"].strip()],
    "loader": "fabric",
    "minimum_loader_version": mod["depends"]["fabricloader"].removeprefix(">="),
    "minimum_java_version": int(mod["depends"]["java"].removeprefix(">=")),
    "required_mods": [d for d in mod["depends"] if d not in ("fabricloader", "minecraft", "java")],
    "file_name": jar.name,
    "download_url": f"https://github.com/{repo}/releases/download/{tag}/{jar.name}",
    "sha256": hashlib.sha256(data).hexdigest(),
    "size_bytes": len(data),
    "release_notes_url": page,
    "published_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
}
text = json.dumps(manifest, indent=2) + "\n"
(out / "manifest.json").write_text(text)
(out / "SHA256SUMS.txt").write_text(
    f"{manifest['sha256']}  {jar.name}\n{hashlib.sha256(text.encode()).hexdigest()}  manifest.json\n")
changelog = (project.parent / "CHANGELOG.md").read_text()
section = re.search(rf"^## {re.escape(version)}\b[^\n]*\n(.*?)(?=^## |\Z)", changelog, re.M | re.S)
if not section:
    sys.exit(f"ERROR: CHANGELOG.md has no section for {version}")
(out / "notes.md").write_text(section.group(1).strip() + "\n")
