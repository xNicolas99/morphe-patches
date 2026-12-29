#!/usr/bin/env python3
"""Every ColorOS port carries a copy of .github/scripts/coloros-standins/runtime/ColorOS.java: a fix there has to reach
all of them. Compares each copy with the template; the two documented differences are allowed and nothing else is."""
import difflib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TEMPLATE = '.github/scripts/coloros-standins/runtime/ColorOS.java'
MARK = "ColorOS stand-ins answer through (generated from"
# The launchers have no service and provider calls (patches/.../coloros/ColorOsTelemetry.kt).
CALLS = ('    /*\n     * Another app\'s service or provider that refuses', '    /**\n     * A stand-in of a ColorOS interface')
WITHOUT_CALLS = {'coloroslauncher', 'onepluslauncher'}
# My Files also answers a storage volume's path.
VOLUME = ('    private static Method getDirectory, getPathHidden', '    /** Remembers the Android object a ColorOS wrapper')
WITH_VOLUME = {'colorosmyfiles'}


def cut(text, marks, where):
    start, end = (text.find(m) for m in marks)
    if text.count(marks[0]) != 1 or end < start:
        raise ValueError(f'{where}: section "{marks[0].split(chr(10))[-1].strip()}" not found')
    return text[:start] + text[end:]


def problems(root=ROOT):
    template = (root / TEMPLATE).read_text(encoding='utf-8')
    out = []
    copies = [p for p in sorted((root / 'extensions').glob('*/src/main/java/org/ungoogled/*/ColorOS.java'))
              if MARK in p.read_text(encoding='utf-8')]
    if not copies:
        out.append('no copy of the ColorOS runtime found')
    for path in copies:
        module, text, where = path.parent.name, path.read_text(encoding='utf-8'), path.relative_to(root)
        app = re.search(r"^ \* What (.+)'s " + re.escape(MARK), text, re.M)
        if not app:
            out.append(f'{where}: no app name in the header')
            continue
        want = template.replace('package org.ungoogled.APP;', f'package org.ungoogled.{module};').replace('APP_NAME', app[1])
        try:
            if module in WITHOUT_CALLS:
                want = cut(want, CALLS, TEMPLATE)
            if module in WITH_VOLUME:
                text = cut(text, VOLUME, where)
        except ValueError as e:
            out.append(str(e))
            continue
        if text != want:
            diff = list(difflib.unified_diff(want.splitlines(), text.splitlines(), 'template', str(where), lineterm='', n=1))
            out.append('\n'.join([f'{where} differs from {TEMPLATE}:'] + diff[2:14]))
    # A port that shares the runtime but lost the header would otherwise go unseen.
    for path in sorted((root / 'extensions').glob('coloros*/src/main/java/org/ungoogled/*/ColorOS.java')):
        if path not in copies:
            out.append(f'{path.relative_to(root)}: header does not name the template')
    return out, len(copies)


if __name__ == '__main__':
    found, count = problems()
    if found:
        print('\n'.join(found), file=sys.stderr)
        sys.exit(1)
    print(f'{count} ColorOS runtime copies match the template')
