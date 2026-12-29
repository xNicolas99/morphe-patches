#!/usr/bin/env python3
"""Publish a signed MPP from GitHub Actions on main. The signing key never reaches this script.

A release is pending while gradle.properties names a newer version than patches-bundle.json.
  pending                     print true or false
  manifest FILE               write the source JSON that bundle.py signs
  publish DIRECTORY           publish the output directory of bundle.py sign
"""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
import time
from urllib.request import urlopen

ROOT = Path(__file__).resolve().parents[2]
REPOSITORY = "https://github.com/xNicolas99/morphe-patches"
RAW = "https://raw.githubusercontent.com/xNicolas99/morphe-patches"
SOURCE = "patches-bundle.json"
# Installations from before the source on main still read this branch. It also stores the packages.
STORE = "honeyboard-preview"


def number(version):
    match = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)-dev\.(\d+)", version)
    if not match:
        raise ValueError(f"Expected a version like 2.11.0-dev.30, not {version}")
    return tuple(map(int, match.groups()))


def versions(root):
    """The version of the code and the published one."""
    code = re.findall(r"^version\s*=\s*(\S+)", (root / "gradle.properties").read_text(encoding="utf-8"), re.M)
    if len(code) != 1:
        raise ValueError("Expected one version in gradle.properties")
    return code[0], json.loads((root / SOURCE).read_text(encoding="utf-8"))["version"]


def pending(root):
    code, published = versions(root)
    if number(code) < number(published):
        raise ValueError(f"{code} is older than the published {published}")
    return code != published


def manifest(root, commit="0" * 40):
    """The source JSON for the current version, with the key the Manager already trusts."""
    version, _ = versions(root)
    patches = json.loads((root / "patches-list.json").read_text(encoding="utf-8"))
    if patches["version"] != version:
        raise ValueError("Regenerate patches-list.json")
    apps = {app["packageName"] for patch in patches["patches"] for app in patch["compatiblePackages"] or ()}
    return {
        "created_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S"),
        "description": f"Nicolas Patches covers {len(patches['patches'])} patches for {len(apps)} Android packages. "
                       "The changelog lists what changed for each app.",
        "download_url": f"{RAW}/{commit}/patches-{version}.mpp",
        "version": version,
        "public_key": json.loads((root / SOURCE).read_text(encoding="utf-8"))["public_key"],
        "page_url": f"{REPOSITORY}/tree/main",
    }


def write(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def git(folder, *args):
    return subprocess.run(["git", "-C", str(folder), *args], check=True, text=True, stdout=subprocess.PIPE).stdout.strip()


def commit(folder, message):
    git(folder, "-c", "user.name=github-actions[bot]",
        "-c", "user.email=41898282+github-actions[bot]@users.noreply.github.com", "commit", "--quiet", "-m", message)
    return git(folder, "rev-parse", "HEAD")


def download(url):
    """The file as the Manager will get it. A new commit can take a moment to appear."""
    for attempt in range(6):
        try:
            with urlopen(url, timeout=60) as response:
                return response.read(1 << 26)
        except OSError:
            if attempt == 5:
                raise
            time.sleep(10)


def readme(version):
    return f"""# Nicolas Patches · {version}

Die bestehende Quelle bleibt aktiv. Sie liefert dasselbe signierte Paket wie die [Hauptquelle auf main]({REPOSITORY}). Wer sie schon im Morphe Manager eingerichtet hat, kann sie dort aktualisieren. Für neue Installationen unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** diese Adresse eintragen.

```text
{RAW}/main/{SOURCE}
```

[Anleitung und Katalog](source/README.md) · [Änderungen](source/CHANGELOG.md) · [Signierte MPP](patches-{version}.mpp) · [SHA-256](SHA256SUMS) · [Quellcode](source)
"""


def publish(root, signed, verify, fetch=download):
    """Store the package, check the public download, then switch main and the older source to it.

    Every push is a plain fast-forward. A failure leaves the published source as it was, and the
    workflow can be run again.
    """
    if not pending(root):
        print("Already published")
        return None
    version, _ = versions(root)
    name = f"patches-{version}.mpp"
    package = (signed / name).read_bytes()
    checksum = (signed / "SHA256SUMS").read_bytes()
    verify(package, manifest(root))
    git(root, "fetch", "--quiet", "origin", "main", STORE)
    head = git(root, "rev-parse", "HEAD")
    if git(root, "rev-parse", "origin/main") != head:
        raise ValueError("main has moved on. Run the workflow again on the newest commit.")
    with TemporaryDirectory() as tmp:
        store = Path(tmp, "store")
        git(root, "worktree", "add", "--quiet", "--detach", str(store), f"origin/{STORE}")
        try:
            (store / name).write_bytes(package)
            (store / "SHA256SUMS").write_bytes(checksum)
            git(store, "add", name, "SHA256SUMS")
            if git(store, "status", "--porcelain"):
                stage = commit(store, f"build: stage signed Nicolas Patches {version} for the main source [skip ci]")
                git(root, "push", "--quiet", "origin", f"{stage}:refs/heads/{STORE}")
            else:  # An earlier run got this far.
                stage = git(store, "rev-parse", "HEAD")

            source = manifest(root, stage)
            verify(fetch(source["download_url"]), source)
            write(root / SOURCE, source)
            git(root, "add", SOURCE)
            released = commit(root, f"release: publish signed Nicolas Patches {version}")
            git(root, "push", "--quiet", "origin", "HEAD:refs/heads/main")

            write(store / SOURCE, source)
            (store / "README.md").write_text(readme(version), encoding="utf-8")
            git(store, "rm", "-r", "--quiet", "--cached", "--ignore-unmatch", "source")
            git(store, "read-tree", "--prefix=source/", released)
            git(store, "add", SOURCE, "README.md")
            mirror = commit(store, f"release: mirror {version} for existing Morphe installations [skip ci]")
            git(root, "push", "--quiet", "origin", f"{mirror}:refs/heads/{STORE}")
        finally:
            git(root, "worktree", "remove", "--force", str(store))
    print(f"Published {version} at {released}")
    return released


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    modes = parser.add_subparsers(dest="action", required=True)
    modes.add_parser("pending")
    modes.add_parser("manifest").add_argument("file", type=Path)
    modes.add_parser("publish").add_argument("directory", type=Path)
    args = parser.parse_args()
    if args.action == "pending":
        print(str(pending(ROOT)).lower())
    elif args.action == "manifest":
        write(args.file, manifest(ROOT))
    else:
        import bundle
        publish(ROOT, args.directory, bundle.verify)


if __name__ == "__main__":
    main()
