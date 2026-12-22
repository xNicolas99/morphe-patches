"""Regression tests for the generated catalog and the hand-written guide."""
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from project_docs import app_index, render, section


class ProjectDocsTest(unittest.TestCase):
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
