"""Regression tests for the generated catalog and the hand-written guide."""
import unittest
from pathlib import Path

from project_docs import app_index, render, section


class ProjectDocsTest(unittest.TestCase):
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
