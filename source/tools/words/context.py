"""Build small two- and three-word models from CC0 sentences. Run after generate.py."""
import argparse
from collections import Counter, defaultdict
from hashlib import sha256
from pathlib import Path
import re
from urllib.request import urlopen

REVISION = "081ceb28144c3176f7c07cbb59aacf536504d9c8"
BASE = f"https://raw.githubusercontent.com/common-voice/common-voice/{REVISION}/server/data/"
CONFIG = {
    "de": (6479, "de6bd33fc5742350690fa4be6197aafd9be2c6c9fe4b70b8c5c8670971acc117"),
    "en": (8526, "31ac8e200449ebd7aee4a8c6bd16d4dafd076cf11f7c3efe1035f0283712d136"),
}
WORDS = Path(__file__).resolve().parents[2] / "patches/src/main/resources/samsungkeyboard/words"
# Supplement read-aloud text with a few everyday constructions written for this keyboard (CC0).
EXAMPLES = {
    "de": ["ich gehe heute Abend", "ich gehe heute noch", "ich gehe heute einkaufen",
           "ich bin gleich da", "ich bin gerade unterwegs", "ich bin zu Hause",
           "wie geht es dir", "bis morgen früh", "vielen Dank für deine Hilfe", "guten Morgen zusammen"],
    "en": ["i am on my way", "i am going home", "i will be there",
           "have a nice day", "how are you doing", "thank you very much", "see you tomorrow morning"],
}


def rows(data, language, size):
    words = (WORDS / f"{language}.txt").read_text(encoding="utf-8").splitlines()[:size]
    allowed = {word.lower(): word for word in words}
    counts = defaultdict(Counter)

    def add(sentence, weight):
        prev = []
        for raw in sentence.lower().split():
            if raw in allowed or raw in ("a", "i"):
                if raw in allowed:
                    for length in range(1, len(prev) + 1):
                        counts[" ".join(prev[-length:])][allowed[raw]] += weight
                prev = (prev + [raw])[-2:]
            else:
                prev = []

    for sentence in re.split(r"[^a-zA-ZäöüÄÖÜß \t]+", data):
        add(sentence, 1)
    for sentence in EXAMPLES[language]:
        add(sentence, 8)
    for context, ranked in sorted(counts.items()):
        best = [w for w, count in sorted(ranked.items(), key=lambda p: (-p[1], p[0]))[:5] if count >= 2]
        if best:
            yield "\t".join([language, context, *best]) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", type=Path, help="Common Voice server/data directory")
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    output = []
    for language, (size, digest) in CONFIG.items():
        name = f"{language}/sentence-collector.txt"
        if args.data:
            content = (args.data / name).read_bytes()
        else:
            with urlopen(BASE + name, timeout=30) as reply:
                content = reply.read()
        if sha256(content).hexdigest() != digest:
            raise SystemExit(f"Unexpected digest for {name}")
        records = list(rows(content.decode(), language, size))
        print(language, len(records), "contexts")
        output.extend(records)
    result = "".join(output).encode()
    path = WORDS / "context.txt"
    if args.check:
        if result != path.read_bytes():
            raise SystemExit("Regenerate context.txt")
    else:
        path.write_bytes(result)


if __name__ == "__main__":
    main()
