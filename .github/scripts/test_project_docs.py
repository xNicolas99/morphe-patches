"""Regression tests for the generated catalog and the hand-written guide."""
import json
import re
import subprocess
import sys
import tempfile
import unittest
from datetime import date, datetime
from pathlib import Path

from project_docs import app_index, render, section

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "tools/signing"))
from publish import number


def check_release_notes(notes, version, app_names):
    """Keep the current entry readable by Morphe's per-app changelog filter."""
    sections = re.split(r"^## ", notes, flags=re.M)
    if len(sections) < 2:
        raise ValueError("Missing version heading in CHANGELOG.md")
    title, _, body = sections[1].partition("\n")
    if not re.fullmatch(re.escape(version) + r" \(\d{4}-\d{2}-\d{2}\)", title):
        raise ValueError(f"Start CHANGELOG.md with '## {version} (YYYY-MM-DD)'")
    current = date.fromisoformat(title[-11:-1])
    if len(sections) > 2:
        previous = re.fullmatch(r"\S+ \((\d{4}-\d{2}-\d{2})\)", sections[2].splitlines()[0])
        if previous and current < date.fromisoformat(previous[1]):
            raise ValueError("Current release date precedes the previous release")
    for line in body.splitlines():
        if not re.match(r"^[-+*] ", line):
            continue
        if re.match(r"(?i)(\*\*.+?:\*\*\s*)?add(ed)?\s+experimental\s+support\s+for\b", line[2:]):
            continue
        line = re.sub(r"\]\([^)]*\)", "]", line)
        # A scoped bullet is matched only by its scope, never by its description.
        scope = re.match(r"^\*\*(.+?):\*\*(.*)", line[2:])
        if scope:
            if scope[1].split(" - ")[0] in app_names and scope[2].strip():
                return
        elif any(len(name) >= 3 and re.search(
                r"(?<!\w)(?<!\w\.)" + re.escape(name) + r"(?!\w)(?!\.\w)", line, re.I)
                for name in app_names):
            return
    raise ValueError(f"Name an affected app from patches-list.json in a bullet for {version}")


def check_source(source, properties):
    """The published source is complete, and the code has that version or a newer one still to be published."""
    version = source["version"]
    code = re.findall(r"^version\s*=\s*(\S+)", properties, re.M)
    if len(code) != 1 or number(code[0]) < number(version):
        raise ValueError("The code is older than the published source")
    if not re.fullmatch(r"https://raw\.githubusercontent\.com/xNicolas99/morphe-patches/"
                        r"[a-f0-9]{40}/patches-" + re.escape(version) + r"\.mpp", source["download_url"]):
        raise ValueError("Expected this release pinned to an immutable repository revision")
    if source["public_key"] != "339l5h+YSvrF8/a9eMJJZ8zi9PozGlOOlWJAoOraTUY=":
        raise ValueError("Unexpected signing key")
    datetime.fromisoformat(source["created_at"])


class ProjectDocsTest(unittest.TestCase):
    def test_public_workflows_stay_on_github_runners(self):
        # A check for accidental changes, never the permission boundary.
        for path in Path(__file__).resolve().parents[1].joinpath("workflows").glob("*.y*ml"):
            text = path.read_text(encoding="utf-8")
            with self.subTest(path=path):
                self.assertNotIn("self-hosted", text.lower())
                jobs = re.findall(r"^\s*runs-on:[ \t]*(.*)$", text, re.M)
                self.assertTrue(jobs)
                for target in jobs:
                    self.assertEqual(target.strip(), "ubuntu-24.04")

    def test_published_version_has_app_notes(self):
        root = Path(__file__).resolve().parents[2]
        source = json.loads((root / "patches-bundle.json").read_text(encoding="utf-8"))
        catalog = json.loads((root / "patches-list.json").read_text(encoding="utf-8"))
        properties = (root / "gradle.properties").read_text(encoding="utf-8")
        check_source(source, properties)
        self.assertRegex(properties, rf"(?m)^version\s*=\s*{re.escape(catalog['version'])}$")
        apps = {app["name"] for patch in catalog["patches"]
                for app in patch["compatiblePackages"] or [] if app.get("name")}
        check_release_notes((root / "CHANGELOG.md").read_text(encoding="utf-8"), catalog["version"], apps)

    def test_reject_unpinned_or_inconsistent_source(self):
        root = Path(__file__).resolve().parents[2]
        source = json.loads((root / "patches-bundle.json").read_text(encoding="utf-8"))
        props = (root / "gradle.properties").read_text(encoding="utf-8")
        url = source["download_url"]
        next_version = re.sub(r"\d+$", lambda m: str(int(m[0]) + 1), source["version"])
        check_source(source, f"version = {next_version}")
        for altered in (dict(version="0.0.0"), dict(version=next_version), dict(public_key="other"),
                        dict(download_url=re.sub(r"/[0-9a-f]{40}/", "/main/", url)),
                        dict(download_url=url.replace("xNicolas99/", "another/")),
                        dict(download_url=url + "?query"), dict(created_at="invalid")):
            with self.subTest(altered=altered), self.assertRaises(ValueError):
                check_source(dict(source, **altered), props)

    def test_app_notes_do_not_leak_between_versions(self):
        heading = "## 1.0-dev.2 (2026-12-22)\n\n"
        previous = "\n\n## 1.0-dev.1 (2026-12-21)\n\n- Samsung Keyboard updated."
        apps = {"Samsung Keyboard", "YouTube"}
        check_release_notes(heading + "- Samsung Keyboard updated.", "1.0-dev.2", apps)
        check_release_notes(heading + "- **YouTube:** Updated.", "1.0-dev.2", apps)
        for invalid in (heading + "- Fixed a bug.", heading + "- com.youtube.app updated.",
                        heading + "- [Fixed](https://site/YouTube/issue)",
                        heading + "- Added experimental support for YouTube.",
                        heading.replace("12-22", "12-20") + "- YouTube changed.",
                        heading.replace("12-22", "12-32") + "- YouTube changed.",
                        heading + "- **Other:** YouTube changed.", heading + "YouTube changed.",
                        "## 1.0-dev.2 (22. Dezember 2026)\n- YouTube updated.", previous):
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                check_release_notes(invalid + previous, "1.0-dev.2", apps)

    def generate(self, text, patches=(), check=False):
        script = Path(__file__).with_name("generate_patches_readme.py")
        with tempfile.TemporaryDirectory() as directory:
            readme = Path(directory) / "README.md"
            catalog = Path(directory) / "patches-list.json"
            readme.write_text(text, encoding="utf-8")
            catalog.write_text(json.dumps({"version": "1.0", "patches": patches}), encoding="utf-8")
            args = [sys.executable, "-B", script, "owner/repo", "main", catalog, readme]
            if check:
                args.append("--check")
            result = subprocess.run(args, capture_output=True, text=True)
            return result, readme.read_text(encoding="utf-8")

    def test_mixed_targets_share_one_listing(self):
        item = {"packageName": "org.example", "name": "Demo"}
        specific = dict(item, targets=[{"version": "2", "versionCodes": {"ARM64_V8A": 123}}])
        general = dict(item, targets=[{"version": "2"}, {"version": "1"}])
        catalog = [{"name": "One", "compatiblePackages": [specific]},
                   {"name": "Two", "compatiblePackages": [general]}]
        for order in (catalog, catalog[::-1]):
            result, text = self.generate("<!-- PATCHES_START -->\n<!-- PATCHES_END -->", order)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual(text.count("<summary>"), 1)
            self.assertIn("2 patches</summary>", text)
            self.assertIn("**Supported version(s):** 2, 1\n", text)

    def test_patch_names_are_plain_text(self):
        patches = [{"name": "Paste clipboard images", "description": "Notes"},
                   {"name": "One | Two"}]
        result, text = self.generate("<!-- PATCHES_START -->\n<!-- PATCHES_END -->", patches)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("| Paste clipboard images | Notes |", text)
        self.assertIn("| One &#124; Two |", text)
        self.assertNotIn("](#", text)

    def test_patch_markers_fail_closed(self):
        start = "<!-- PATCHES_START -->"
        expanded = "<!-- PATCHES_START EXPANDED -->"
        end = "<!-- PATCHES_END -->"
        for text in ("", start, end, end + start, start + expanded + end, start + end + end,
                     start + end + start + end):
            for check in (True, False):
                with self.subTest(text=text, check=check):
                    result, after = self.generate(text, check=check)
                    self.assertNotEqual(result.returncode, 0)
                    self.assertIn("PATCHES_START", result.stderr)
                    self.assertEqual(after, text)

    def test_patch_markers_preserve_mode_and_surrounding_text(self):
        for mode, tag in (("", "<details>"), (" EXPANDED", "<details open>")):
            before = f"Intro\n<!-- PATCHES_START{mode} -->"
            after = "<!-- PATCHES_END -->\nOutro"
            patches = [{"name": "Example"}]
            initial = before + "stale" + after
            stale, unchanged = self.generate(initial, patches, check=True)
            self.assertNotEqual(stale.returncode, 0)
            self.assertEqual(unchanged, initial)
            result, text = self.generate(initial, patches)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertTrue(text.startswith(before) and text.endswith(after))
            self.assertIn(tag, text)
            checked, second = self.generate(text, patches, check=True)
            self.assertEqual(checked.returncode, 0, checked.stderr)
            self.assertEqual(second, text)

    def test_package_index(self):
        item = {"packageName": "org.example", "name": "A | <demo>", "apkFileType": "APK"}
        catalog = [{"name": "One", "compatiblePackages": [item, item, {"packageName": "z.example"}]},
                   {"name": "Two", "compatiblePackages": [item]},
                   {"name": "Universal", "compatiblePackages": None}]
        text, total = app_index(catalog)
        self.assertEqual(total, 2)
        self.assertIn("A &#124; &lt;demo&gt; | `org.example` | 2 | APK", text)
        self.assertIn("`z.example` | 1 | –", text)
        self.assertEqual(app_index(list(reversed(catalog))), (text, total))

    def test_markers_fail_closed(self):
        for text in ("", "<!-- X_START -->", "<!-- X_END --><!-- X_START -->",
                     "<!-- X_START --><!-- X_START --><!-- X_END -->"):
            with self.assertRaises(ValueError):
                section(text, "X", "new")

    def test_updates_are_idempotent_and_preserve_instructions(self):
        root = Path(__file__).resolve().parents[2]
        data = {"version": "1.0-dev.1", "patches": []}
        readme = "Intro\n<!-- APP_SUMMARY_START --><!-- APP_SUMMARY_END -->\n<!-- APP_INDEX_START --><!-- APP_INDEX_END -->"
        guide = "Before\n<!-- PROJECT_STATE_START -->stale<!-- PROJECT_STATE_END -->\nAfter"
        first = render(root, data, readme, guide)
        self.assertEqual(first, render(root, data, *first))
        data["version"] = "2.0"
        updated, instructions = render(root, data, *first)
        self.assertTrue(updated.startswith("Intro\n"))
        self.assertNotIn("Testversion", updated)
        self.assertIn("`2.0`", instructions)
        self.assertNotIn("stale", instructions)
        self.assertTrue(instructions.startswith("Before\n") and instructions.endswith("\nAfter"))


if __name__ == "__main__":
    unittest.main()
