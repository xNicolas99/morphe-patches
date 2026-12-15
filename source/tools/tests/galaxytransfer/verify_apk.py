"""Check the compiled private Galaxy copy. Pass paths to aapt2 and the APK."""
import re
import subprocess
import sys


def check(xml):
    if 'package="org.ungoogled.galaxytest"' not in xml or 'android:sharedUserId' in xml:
        raise ValueError("Expected a separate Galaxy test copy")
    # All component declarations are direct children of the application element.
    parts = re.split(r"(?m)^(?=          E: )", xml)
    providers = [p for p in parts if p.startswith("          E: provider ")]
    if any("HoneyIndexableSearchProvider" in p or "android.permission.READ_SEARCH_INDEXABLES" in p
           for p in providers):
        raise ValueError("Samsung's system search provider cannot be private and must be omitted")
    if len(providers) != 16:
        raise ValueError("Unexpected provider count for 594075400")
    files = [p for p in providers if "androidx.core.content.FileProvider" in p]
    if len(files) != 1 or not re.search(r":grantUriPermissions\(.*?\)=true", files[0]):
        raise ValueError("Missing FileProvider grant support")
    exposed = [p for p in parts if re.search(r":exported\(.*?\)=true", p)]
    if len(exposed) != 1 or "org.ungoogled.honeyboardexport.TransferActivity" not in exposed[0]:
        raise ValueError("Only the test launcher may be exported")
    if [p for p in parts if '":report"' in p] != exposed:
        raise ValueError("The launcher must have its own process")
    imes = [p for p in parts if "android.permission.BIND_INPUT_METHOD" in p]
    if len(imes) != 2 or not all(re.search(r":enabled\(.*?\)=false", p) for p in imes):
        raise ValueError("The copy must have two disabled input services")
    for activity in ("languagesandtypes.ui.LanguagesAndTypesActivity", "smarttyping.predictivetext.PredictiveTextSettings"):
        if not any(p.startswith("          E: activity ") and (".settings." + activity + '"') in p for p in parts):
            raise ValueError("Missing settings activity " + activity)


if __name__ == "__main__":
    aapt2, apk = sys.argv[1:]
    check(subprocess.check_output([aapt2, "dump", "xmltree", apk, "--file", "AndroidManifest.xml"], text=True))
    print("Private Galaxy manifest verified. Both settings screens remain available without system search.")
    resources = subprocess.check_output([aapt2, "dump", "resources", apk], text=True)
    if not re.search(r"resource 0x7f12004c raw/language\s+\(\) \(file\) res/[^\s]+\.json", resources):
        raise ValueError("Unexpected raw/language resource ID")
    print("Bundled Samsung language catalog resource verified.")
