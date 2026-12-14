#!/usr/bin/env python3
"""Regenerate the two public-domain completion lists from pinned Common Voice sentence files."""

import argparse
import hashlib
from collections import Counter
from pathlib import Path
import re
from urllib.request import urlopen


OUTPUT = Path(__file__).resolve().parents[2] / "patches/src/main/resources/samsungkeyboard/words"
REVISION = "081ceb28144c3176f7c07cbb59aacf536504d9c8"
BASE = f"https://raw.githubusercontent.com/common-voice/common-voice/{REVISION}/server/data/"
INPUTS = {
    "de/sentence-collector.txt": "de6bd33fc5742350690fa4be6197aafd9be2c6c9fe4b70b8c5c8670971acc117",
    "en/sentence-collector.txt": "31ac8e200449ebd7aee4a8c6bd16d4dafd076cf11f7c3efe1035f0283712d136",
    "LICENSE": "bf474cdfd02e162603358e4e3615182018cad27593d2bf5e75ca13e4a5a6af0c",
}
# Avoid fragments of contractions, identifiers, words with accents outside the alphabet, etc.
TOKEN = re.compile(r"(?<![\w’'])[a-zA-ZäöüÄÖÜß]{2,30}(?![\w’'])")
# Editorial exclusions from this particular sample. This is not a general content filter.
EXCLUDE = {
    "de": set("""
        agathe alexa alexander ali alice alma amanda anke anna anne annegret arsch axel ben benno bert bibi
        biden blöd blöde blöden bob boris brüste charlotte christian chuck claudia common david de deep deppen
        dieter dominik drosten dumbledore dörte eduard egon elena elias elmar ender ene erektion erich erika
        erna erwin eva felix ferdinand finn frank franz frederik fresh friedrich fritz gandalf geely gerda
        gerhard geschlechtsverkehr gundula gustav günther hanna hannah hans harald harry hartz hasso heavy
        heike heinz herbert hermine horst hugo idiot idioten inge ingo jan jenny jens joachim johannes jonas
        julia justus jürgen kaja karin karl karola katharina kilian kirsten klaus konstantin la lara lawrence
        laß lea lina lisa luca lukas luke löw lübcke magnus malte manfred maria mariechen marina markus martin
        mats max meier melanie mia michael michaela mohammed muschi mustermann nancy nans nazi nazis neumann
        nils norbert norris of orgasmus pascal paul peter petra pit potter pritlove putin ralf ramona remus rex
        richard rick rico rolf rona rudi sabine sabrina samuel sandra sarah scheiß scheiße se sebastian serafina
        sex silvio sommerfeld sophie st stefan stefanie stella strasse susanne susi tessa thaddäus theresa thomas
        tim tina torge tristan trottel trump verarscht walter werner whitney wieviele willi wochende
    """.split()),
    "en": set("""
        ass breasts cock damn damned dickens dumb idiot idiotic internationalism jerk puss sex sexual virgins
    """.split()),
}
# Allow a few rarer words relevant to typing, still ranked by their actual corpus frequency.
TYPING = {
    "de": {"wörterbuch", "wörterbücher", "tastaturen", "zwischenablage", "vorschläge", "rechtschreibprüfung"},
    "en": {"keyboard", "keyboards", "dictionary", "dictionaries", "smartphone", "smartphones", "clipboard"},
}

# These German forms occur almost exclusively at the start of sentences in the source.
LOWERCASE = set("""
    außerdem gib woher hoffentlich sobald daraufhin welch stell bring normalerweise seitdem sieh woran
    vergiss vermutlich bleib guck nehmt zudem wobei gebt setz insgesamt währenddessen grüß denk dreh
    gestatten navigiere worin dummerweise erzähl hilf unterschätze lies wieso wer
""".split())


def vocabulary(lang, sentences):
    forms = Counter(w for w in TOKEN.findall(sentences) if w.islower() or w.istitle())
    counts = Counter()
    for word, count in forms.items():
        counts[word.lower()] += count
    for word, count in sorted(counts.items(), key=lambda pair: (-pair[1], pair[0])):
        if word in EXCLUDE[lang] or (count < 4 and word not in TYPING[lang]):
            continue
        if lang == "en":
            if forms[word] * 5 >= count and word.isascii() and (forms[word] >= 2 or count < 4 or word == "hi"):
                yield word
        else:
            # Keep German nouns capitalized. Sentence-initial words often have both forms.
            yield word.capitalize() if forms[word] * 5 < count and word not in LOWERCASE else word


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="compare files without writing")
    parser.add_argument("--data", type=Path, help="local Common Voice server/data directory for offline builds")
    args = parser.parse_args()
    outputs = {}
    for name, digest in INPUTS.items():
        if args.data:
            data = (args.data / name).read_bytes()
        else:
            with urlopen(BASE + name, timeout=30) as response:
                data = response.read()
        if hashlib.sha256(data).hexdigest() != digest:
            raise SystemExit(f"Unexpected SHA-256 for {name}")
        if name == "LICENSE":
            outputs[name] = data
            continue
        lang = name.split("/")[0]
        words = list(vocabulary(lang, data.decode("utf-8")))
        outputs[f"{lang}.txt"] = ("\n".join(words) + "\n").encode("utf-8")
        print(lang, len(words))
    for filename, data in outputs.items():
        path = OUTPUT / filename
        if args.check:
            if path.read_bytes() != data:
                raise SystemExit(f"Out of date: {path}")
        else:
            path.write_bytes(data)


if __name__ == "__main__":
    main()
