#!/usr/bin/env python3
"""Build the DE/EN word lists from pinned inputs. See words/NOTICE.txt for licenses.

For offline use put the Common Voice files under --data with their paths relative
to server/data, and the two Debian downloads at the root of --data, unopened.
"""

import argparse
import hashlib
from collections import Counter
from io import BytesIO, TextIOWrapper
from itertools import chain
from pathlib import Path
import re
import tarfile
from urllib.request import urlopen


OUTPUT = Path(__file__).resolve().parents[2] / "patches/src/main/resources/samsungkeyboard/words"
REVISION = "081ceb28144c3176f7c07cbb59aacf536504d9c8"
BASE = f"https://raw.githubusercontent.com/common-voice/common-voice/{REVISION}/server/data/"
INPUTS = {
    "de/sentence-collector.txt": "de6bd33fc5742350690fa4be6197aafd9be2c6c9fe4b70b8c5c8670971acc117",
    "en/sentence-collector.txt": "31ac8e200449ebd7aee4a8c6bd16d4dafd076cf11f7c3efe1035f0283712d136",
    "de/wiki.de.txt": "0a56f22ef1581449eedebe99c5f55137b339d8bb58d971709b028de3ceebef8c",
    "LICENSE": "bf474cdfd02e162603358e4e3615182018cad27593d2bf5e75ca13e4a5a6af0c",
}
DEBIAN = "https://deb.debian.org/debian/pool/main/"
GERMAN = "wngerman_20161207-15_all.deb"
ENGLISH = "scowl_2020.12.07.orig.tar.gz"
ARCHIVES = {
    GERMAN: (DEBIAN + "i/igerman98/" + GERMAN, "911f25d2695a44331c7c1d352cb760c4b472128840a1799d6bb10bcc832727dc"),
    ENGLISH: (DEBIAN + "s/scowl/" + ENGLISH, "5587667caa20c4891390c2d42dbb4d5c4c3f41bee77af1457ece3ba23fb859cc"),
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


# Handwritten keyboard and messaging terms (CC0), for gaps in older dictionaries.
MESSAGING = {
    "de": """Tastatur Tastaturen Bildschirmfoto Bildschirmfotos Bildschirmaufnahme Screenshot Screenshots
        Bildschirmtastatur Smartphone Smartphones Vorschlag Vorschläge Vorschlagsleiste Texterkennung
        Texteingabe Wortvorhersage Wortvorschläge Wortvervollständigung Autokorrektur Rechtschreibkorrektur
        Rechtschreibprüfung Wörterbuch Wörterbücher Sprachmodell Sprachmodelle Spracherkennung Spracheingabe
        Sprachnachricht Sprachnachrichten Zwischenablage Benachrichtigung Benachrichtigungen herunterladen
        Mikrofon Datenschutz Berechtigung Berechtigungen Handy Handys Emoji Emojis Videotelefonie""",
    "en": """keyboard keyboards screenshot screenshots smartphone smartphones suggestion suggestions
        autocorrect autocorrection autocomplete autocompletion predictive prediction predictions
        spellcheck spellchecker dictionary dictionaries dictation clipboard notification notifications
        microphone emoji emojis download downloads offline online privacy permission permissions""",
}


# Avoid offering these slurs and vulgar terms from the expanded spell-check lists.
# This is an editorial filter on public data, never on a user's input.
OMIT = {
    "de": re.compile(r"^(arsch|hure|schlampe|wichs|schei[ßs]|fotz|neger|nutte|muschi|piss|verarsch)|fick|porno|dildo"),
    "en": re.compile(r"^(nigg[ae]|cunt|dicks?$|dickhead|kike|slut|whore|piss|pussy$|wank|faggot|retards?$)"
                     r"|bitch|shit|fuck|dildo|porn|asshole|arsehole|blowjob|cocksucker"),
}


def source(name, directory):
    url, digest = ARCHIVES[name] if name in ARCHIVES else (BASE + name, INPUTS[name])
    if directory:
        data = (directory / name).read_bytes()
    else:
        with urlopen(url, timeout=90) as response:
            data = response.read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise SystemExit(f"Unexpected SHA-256 for {name}")
    return data


def german_dictionary(package):
    # A Debian package is a Unix ar archive. Only read data.tar.xz from the pinned
    # package in memory. Do not install anything or run package maintainer scripts.
    archive = BytesIO(package)
    if archive.read(8) != b"!<arch>\n":
        raise ValueError("Invalid Debian archive")
    while header := archive.read(60):
        size = int(header[48:58])
        if header[:16].rstrip() == b"data.tar.xz":
            with tarfile.open(fileobj=BytesIO(archive.read(size)), mode="r:xz") as files:
                return files.extractfile("./usr/share/dict/ngerman").read().decode().splitlines()
        archive.seek(size + (size % 2), 1)
    raise ValueError("Missing dictionary archive")


def german_words(directory, sentences):
    # Keep attested forms, supplementing with short forms for conversational
    # words poorly represented in encyclopedic text. Match exact noun casing.
    counts = Counter(TOKEN.findall(sentences))
    with TextIOWrapper(BytesIO(source("de/wiki.de.txt", directory)), encoding="utf-8") as lines:
        for line in lines:
            counts.update(TOKEN.findall(line))
    entries = german_dictionary(source(GERMAN, directory))
    form = re.compile(r"[a-zA-ZäöüÄÖÜß][a-zäöüß]{2,29}")
    allowed = (w for w in entries if form.fullmatch(w) and (counts[w] or len(w) <= 8))
    return sorted(allowed, key=lambda w: (-counts[w], len(w), w))


def english_words(directory, sentences, outputs):
    # SCOWL levels put common forms first. Skip names, abbreviations, rare
    # levels 80 and 95, apostrophe fragments and non-ASCII variants.
    counts = Counter(TOKEN.findall(sentences))
    with tarfile.open(fileobj=BytesIO(source(ENGLISH, directory)), mode="r:gz") as archive:
        root = "scowl-2020.12.07/"
        outputs["SCOWL.txt"] = archive.extractfile(root + "Copyright").read()
        for level in (10, 20, 35, 40, 50, 55, 60, 70):
            words = []
            for variety in ("english", "american", "british"):
                file = archive.extractfile(f"{root}final/{variety}-words.{level}")
                words.extend(w.decode("ascii") for w in file.read().splitlines() if re.fullmatch(b"[a-z]{3,30}", w))
            yield from sorted(words, key=lambda w: (-counts[w], len(w), w))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="compare files without writing")
    parser.add_argument("--data", type=Path, help="directory with pinned inputs for offline builds")
    args = parser.parse_args()
    outputs = {"LICENSE": source("LICENSE", args.data),
               "GPL-3.txt": (Path(__file__).resolve().parents[2] / "LICENSE").read_bytes()}
    for lang in ("de", "en"):
        sentences = source(f"{lang}/sentence-collector.txt", args.data).decode()
        # The context model and automatic corrections use this original prefix.
        words = list(vocabulary(lang, sentences))
        seen = {word.lower() for word in words} | EXCLUDE[lang]
        additions = (german_words(args.data, sentences) if lang == "de"
                     else english_words(args.data, sentences, outputs))
        for word in chain(MESSAGING[lang].split(), additions):
            if word.lower() not in seen and not OMIT[lang].search(word.lower()):
                words.append(word)
                seen.add(word.lower())
        if len(set(w.lower() for w in words)) != len(words) or len(words) < 100_000:
            raise ValueError(f"{lang} vocabulary too small or contains duplicates")
        outputs[f"{lang}.txt"] = ("\n".join(words) + "\n").encode()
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
