"""Synchronise only marked sections of the repository overview and agent guide."""
import html
import re


def section(text, key, content):
    start, end = (f"<!-- {key}_{suffix} -->" for suffix in ("START", "END"))
    if text.count(start) != 1 or text.count(end) != 1 or text.index(end) < text.index(start):
        raise ValueError(f"Expected a single ordered pair of {key} markers")
    return text.split(start)[0] + start + "\n" + content + "\n" + end + text.split(end)[1]


def app_index(patches):
    apps = {}
    for patch in patches:
        for entry in patch.get("compatiblePackages") or ():
            package = entry["packageName"]
            name = entry.get("name") or package
            item = apps.setdefault(package, (name, set(), set()))
            item[1].add(patch["name"])
            if entry.get("apkFileType"):
                item[2].add(entry["apkFileType"])
    rows = [f"<details><summary>Alle {len(apps)} Android-Pakete anzeigen</summary>", "",
            "| App | Android-Paket | Patches | Format |", "|---|---|---:|---|"]
    for package, (name, patches, formats) in sorted(apps.items(), key=lambda p: (p[1][0].casefold(), p[0])):
        label = html.escape(" ".join(name.split())).replace("|", "&#124;")
        rows.append(f"| {label} | `{package}` | {len(patches)} | {', '.join(sorted(formats)) or '–'} |")
    rows.extend(["", "</details>"])
    return "\n".join(rows), len(apps)


def project_state(root, summary):
    def setting(filename, pattern):
        match = re.search(pattern, (root / filename).read_text(encoding="utf-8"), re.M)
        if not match:
            raise ValueError(f"Update project_docs.py for the changed build settings in {filename}")
        return match[1]

    gradle = setting("gradle/wrapper/gradle-wrapper.properties", r"/gradle-([\w.\-]+)-(?:bin|all)\.zip")
    java = setting(".github/workflows/release.yml", r"""^\s*java-version:\s*['"]?([\d.]+)""")
    patcher = setting("gradle/libs.versions.toml", r'^morphe-patcher\s*=\s*"([^"]+)"')
    modules = len(list(root.glob("extensions/*/build.gradle.kts")))
    suites = sorted(p.name for p in (root / "tools/tests").iterdir()
                    if p.is_dir() and re.fullmatch("[a-zA-Z0-9_-]+", p.name)
                    and any(f.is_file() for f in p.iterdir()))
    workflows = sorted(p.name for p in root.glob(".github/workflows/*") if p.suffix in (".yaml", ".yml"))
    return "\n".join([
        f"- {summary} und {modules} Erweiterungsmodule.",
        f"- CI mit Java {java}, Gradle {gradle} und Morphe Patcher {patcher}.",
        "- Workflows in `.github/workflows/` · " + ", ".join(workflows),
        "- Testbereiche in `tools/tests/` · " + ", ".join(suites),
    ])


def render(root, data, readme, guide):
    table, count = app_index(data["patches"])
    version = data["version"]
    summary = f'{len(data["patches"])} Patches für {count} Android-Pakete'
    status = "Testversion" if "-" in version else "Version"
    intro = f'**{summary}** · {status} **{version}** · [App-Übersicht](#unterstützte-apps) · [Patches und Versionen](#patches)'
    readme = section(section(readme, "APP_SUMMARY", intro), "APP_INDEX", table)
    guide = section(guide, "PROJECT_STATE", project_state(root, f"`{version}` · {summary}"))
    return readme, guide
