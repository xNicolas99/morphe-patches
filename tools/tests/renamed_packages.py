#!/usr/bin/env python3
"""The extensions of apps that offer "Change package name" must not name their own stock package at run time.

The patch moves the package, its authorities, permissions and actions in the app's code, but leaves the extension's
literals (Lorg/ungoogled/...) alone: a helper that asks Android for "com.example.app" finds the phone's own copy, or
nothing. It has to ask for Context.getPackageName(). Class names stay, since the classes do not move.

    python3 -B tools/tests/renamed_packages.py [--self-test]
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PATCHES = ROOT / "patches/src/main/kotlin/org/ungoogled/patches"

# (extension module, literal): why the stock name is right there. An entry nothing uses any more is reported.
ALLOWED = {
    ("samsungfinder", "com.samsung.android.app.galaxyfinder/branch"):
        "key Finder's code may carry as a literal; Sources.own() covers the renamed copy",
    ("samsungscreenrecorder", "com.sec.app.screenrecorder"):
        "Projection tries this copy's own package too",
    ("extension", "com.google.android.apps.maps"):
        "key of Maps' own table of Google's builds, which a renamed copy has to give (Shapes.mapsPackage)",
    ("extension", "com.google.android.apps.maps:id/"):
        "last try after the copy's own package: the resource table's name (Shapes.idOf)",
}
# Extensions of apps whose stock package is also the name of something of Android's that no copy renames.
ANDROIDS_OWN = {
    "coloroscontacts": "com.android.contacts is Android's contacts provider authority",
}

TOKEN = re.compile(r'//[^\n]*|/\*.*?\*/|"""(?:\\.|[^\\])*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\'', re.S)
# A class below the package: the last part starts with a capital and is not all capitals (those are actions).
CLASS = re.compile(r"(?:\.[a-z][A-Za-z0-9_]*)*\.[A-Z][A-Za-z0-9_]*[a-z][A-Za-z0-9_]*(?:\$\w+)*$")


def literals(java):
    """(line, text) of each string literal of Java source, comments left out."""
    for m in TOKEN.finditer(java):
        if m[0].startswith('"'):
            yield java.count("\n", 0, m.start()) + 1, m[0].strip('"')


def names_package(text, stock):
    """Whether [text] names [stock] itself rather than one of its classes or a longer other package."""
    for m in re.finditer(r"(?<![\w.])" + re.escape(stock) + r"(?![A-Za-z0-9])", text):
        if not CLASS.match(text[m.end():]):
            return True
    return False


def constant(name, text):
    m = re.search(r"\bconst\s+val\s+" + re.escape(name) + r'(?:\s*:\s*String)?\s*=\s*"([\w.]+)"', text)
    return m and m[1]


def apps():
    """(patch folder, stock package, extension modules) of each app with a "Change package name" patch."""
    shared = "\n".join(p.read_text("utf-8") for p in PATCHES.glob("samsung/*.kt"))
    for patch in sorted(PATCHES.glob("*/**/ChangePackageName*Patch.kt")):
        folder = PATCHES / patch.relative_to(PATCHES).parts[0]
        code = patch.read_text("utf-8")
        everything = "\n".join(p.read_text("utf-8") for p in sorted(folder.rglob("*.kt")))
        given = re.search(r'\bstock\s*=\s*(?:"([\w.]+)"|(\w+))', code)
        stock = given and (given[1] or constant(given[2], everything) or constant(given[2], shared))
        stock = stock or constant("STOCK_PACKAGE", code) or constant("STOCK_PACKAGE", everything)
        if not stock:
            sys.exit(f"{patch.relative_to(ROOT)}: stock package not found")
        yield folder.name, stock, sorted(set(re.findall(r"extensions/(\w+)\.mpe", everything)))


def check():
    problems, used, checked = [], set(), 0
    for folder, stock, modules in apps():
        for module in modules:
            if module in ANDROIDS_OWN:
                continue
            files = sorted((ROOT / "extensions" / module).glob("src/main/java/**/*.java"))
            if not files:
                sys.exit(f"{folder}: no sources of extension {module}")
            checked += 1
            for file in files:
                for line, text in literals(file.read_text("utf-8")):
                    if not names_package(text, stock):
                        continue
                    if (module, text) in ALLOWED:
                        used.add((module, text))
                        continue
                    problems.append(f'{file.relative_to(ROOT)}:{line}: "{text}" is gone in a renamed copy; '
                                    "use Context.getPackageName()")
    problems += [f"allow list entry no longer used: {entry}" for entry in sorted(set(ALLOWED) - used)]
    return problems, checked


def self_test():
    stock = "com.example.app"
    for text in ("com.example.app", "com.example.app/files", "com.example.app_preferences", "com.example.app.ACTION_START",
                 "com.example.app.provider", "content://com.example.app.files/x", "package:com.example.app"):
        assert names_package(text, stock), text
    for text in ("com.example.app.Main", "com.example.app.ui.MainActivity$Inner", "com.example.apple", "org.com.example.app",
                 "com.example.app.encoder.RecordingService", "com.example"):
        assert not names_package(text, stock), text
    java = 'a("x"); // "no"\n/* "no"\n */ b("q\\"r", \'"\', "y"); /** "no" */'
    assert [t for _, t in literals(java)] == ["x", 'q\\"r', "y"], list(literals(java))
    assert [n for n, _ in literals(java)] == [1, 3, 3]


if __name__ == "__main__":
    self_test()
    if "--self-test" not in sys.argv:
        found, count = check()
        if found:
            sys.exit("\n".join(found))
        print(f"renamed packages: {count} extensions name no stock package of their own")
