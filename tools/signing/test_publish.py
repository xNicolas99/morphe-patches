"""Publishes to local throw-away repositories. No network and no real key."""
import json
from pathlib import Path
import subprocess
import tempfile
import unittest

import publish

KEY = "trusted"


def git(folder, *args):
    return subprocess.run(["git", "-C", str(folder), "-c", "user.name=t", "-c", "user.email=t@example.org", *args],
                          check=True, text=True, capture_output=True).stdout.strip()


class PublishTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name)
        self.remote = self.work / "remote.git"
        subprocess.run(["git", "init", "--quiet", "--bare", self.remote], check=True)
        old = self.work / "old"
        subprocess.run(["git", "init", "--quiet", "-b", publish.STORE, old], check=True)
        (old / "patches-2.11.0-dev.29.mpp").write_text("old package")
        (old / "source").mkdir()
        (old / "source/stale").write_text("stale")
        git(old, "add", ".")
        git(old, "commit", "-qm", "store")
        git(old, "push", "-q", self.remote, publish.STORE)
        self.root = self.work / "main"
        subprocess.run(["git", "init", "--quiet", "-b", "main", self.root], check=True)
        git(self.root, "remote", "add", "origin", self.remote)
        (self.root / "gradle.properties").write_text("version = 2.11.0-dev.30\n")
        (self.root / "patches-list.json").write_text(json.dumps({"version": "2.11.0-dev.30", "patches": [
            {"compatiblePackages": [{"packageName": "org.example"}]}, {"compatiblePackages": None}]}))
        self.source({"version": "2.11.0-dev.29", "public_key": KEY})
        git(self.root, "add", ".")
        git(self.root, "commit", "-qm", "code")
        git(self.root, "push", "-q", "origin", "main")
        self.signed = self.work / "signed"
        self.signed.mkdir()
        (self.signed / "patches-2.11.0-dev.30.mpp").write_text("new package")
        (self.signed / "SHA256SUMS").write_text("sum")
        self.checked = []

    def source(self, data):
        (self.root / publish.SOURCE).write_text(json.dumps(data))

    def fetch(self, url):
        commit, name = url.removeprefix(publish.RAW + "/").split("/")
        return git(self.remote, "show", f"{commit}:{name}").encode()

    def verify(self, data, manifest):
        self.assertEqual(manifest["public_key"], KEY)
        if data != b"new package":
            raise ValueError("Invalid MPP signature")
        self.checked.append(manifest["download_url"])

    def tips(self):
        return git(self.remote, "for-each-ref", "--format=%(refname) %(objectname)")

    def show(self, ref):
        return git(self.remote, "show", ref)

    def test_publish(self):
        before = git(self.remote, "rev-parse", "main")
        released = publish.publish(self.root, self.signed, self.verify, self.fetch)
        self.assertEqual(git(self.remote, "rev-parse", "main"), released)
        self.assertEqual(git(self.remote, "rev-parse", "main^"), before)
        self.assertEqual(git(self.remote, "diff", "--name-only", "main^", "main"), publish.SOURCE)
        source = json.loads(self.show(f"main:{publish.SOURCE}"))
        self.assertEqual(source, json.loads(self.show(f"{publish.STORE}:{publish.SOURCE}")))
        self.assertEqual((source["version"], source["public_key"]), ("2.11.0-dev.30", KEY))
        self.assertEqual(self.fetch(source["download_url"]), b"new package")
        self.assertIn("2 patches for 1 Android", source["description"])
        self.assertEqual(len(self.checked), 2)
        files = git(self.remote, "ls-tree", "-r", "--name-only", publish.STORE).splitlines()
        self.assertIn("source/gradle.properties", files)
        self.assertIn("patches-2.11.0-dev.29.mpp", files)
        self.assertNotIn("source/stale", files)
        self.assertIn("dev.30", self.show(f"{publish.STORE}:README.md"))
        after = self.tips()
        self.assertIsNone(publish.publish(self.root, self.signed, self.verify, self.fetch))
        self.assertEqual(self.tips(), after)

    def test_bad_package_changes_nothing(self):
        before = self.tips()
        (self.signed / "patches-2.11.0-dev.30.mpp").write_text("altered")
        with self.assertRaises(ValueError):
            publish.publish(self.root, self.signed, self.verify, self.fetch)
        self.assertEqual(self.tips(), before)

    def test_bad_download_keeps_source_and_can_be_repeated(self):
        before = git(self.remote, "rev-parse", "main")
        with self.assertRaises(ValueError):
            publish.publish(self.root, self.signed, self.verify, lambda url: b"altered")
        self.assertEqual(git(self.remote, "rev-parse", "main"), before)
        self.assertNotIn("source", git(self.root, "status", "--porcelain"))
        self.assertIsNotNone(publish.publish(self.root, self.signed, self.verify, self.fetch))

    def test_newer_main_wins(self):
        other = self.work / "other"
        subprocess.run(["git", "clone", "--quiet", "-b", "main", self.remote, other], check=True, capture_output=True)
        (other / "more").write_text("x")
        git(other, "add", ".")
        git(other, "commit", "-qm", "more")
        git(other, "push", "-q", "origin", "main")
        before = self.tips()
        with self.assertRaisesRegex(ValueError, "moved on"):
            publish.publish(self.root, self.signed, self.verify, self.fetch)
        self.assertEqual(self.tips(), before)

    def test_pending(self):
        self.assertTrue(publish.pending(self.root))
        self.source({"version": "2.11.0-dev.30"})
        self.assertFalse(publish.pending(self.root))
        for published in ("2.11.0-dev.31", "2.12.0-dev.1", "main"):
            self.source({"version": published})
            with self.assertRaises(ValueError):
                publish.pending(self.root)


if __name__ == "__main__":
    unittest.main()
