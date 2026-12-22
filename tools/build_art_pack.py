"""Builds the optional local art pack for the game from "The ASCII Art Emporium (labelled)".

The collection (https://huggingface.co/datasets/Csplk/The.ASCII.Art.Emporium.labelled) holds
hundreds of thousands of hand-drawn ASCII pieces, labelled by the folder they were filed under.
This script keeps the pieces that fit the game's scene (small, pure ASCII, drawn rather than
written) and writes them to art-pack/pack.json, where the game looks them up by subject.

The art belongs to the artists who drew it and is shared as CC BY-NC-SA 4.0: non-commercial use,
credit, same licence. Signatures inside the drawings are kept on purpose. The pack is for playing
on your own machine and is not committed to the repository.

Usage:
    pip install pyarrow
    python tools/build_art_pack.py <folder with the pieces/*.parquet files> [output folder]
"""
import collections
import glob
import json
import os
import re
import sys

MAX_LINES = 11
MAX_WIDTH = 30
MIN_LINES = 5
MIN_WIDTH = 9
MIN_INK = 40

# Folders whose pictures do not belong into a fantasy adventure, or are often not family friendly.
UNWANTED = {
    "sports", "logos", "logo", "words", "fonts", "font", "sigs", "sig", "computers", "computer", "electronics",
    "electro", "starwars", "startrek", "television", "movies", "tvmovies", "peanuts", "comics", "cartoons",
    "cartchar", "crtoon", "anime", "christmas", "xmas", "easter", "holiday", "holidays", "wedding", "valentine",
    "cuddle", "teddy", "toys", "gestures", "body", "bodypart", "parts", "women", "girls", "nude", "sex", "erotic",
    "pr0n", "adult", "love", "kiss", "school", "transportation", "transp", "vehicles", "airplanes", "cars",
    "music", "musicians", "soccer", "basketball", "baseball", "football", "golf", "tiefighter", "space",
    "aliens", "cameras", "phones", "telephone", "business", "money", "emoticons", "smileys", "smiley", "faces",
    "stickman", "doodles", "escher", "tgiving", "thanksgiving", "nerdboy", "cowfall", "tophatma", "political",
    "politics", "military", "scarecrow", "scarecrows", "smscript", "teddybear", "birthday", "guns", "war", "tanks", "drugs", "smoking", "alcohol", "toilet", "bathroom",
}
# Labels that say nothing about what the picture shows.
VAGUE = {
    "animals", "people", "objects", "misc", "various", "other", "others", "art", "ascii", "pics", "pictures",
    "little", "small", "big", "large", "new", "old", "more", "land", "nature", "outdoors", "places", "resources",
    "mythology", "myth", "mythical", "mythos", "creatures", "wildlife", "zoo", "farm", "pets", "aquatic", "water",
    "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november",
    "december", "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec", "one", "two",
    "three", "four", "five", "six", "challenge", "line", "design", "activities", "events", "occupations",
    "accessories", "clothing", "cloth", "food", "drink", "drinks", "plants", "buildings", "building", "build",
    "megaascii", "augsep", "sepoct", "saaas", "saaa", "variousdeluxe", "oddssods", "oddsends", "novdec",
    "janfeb", "marapr", "mayjun", "julaug", "furniture", "weapons", "nautical", "religion", "health", "kids", "men", "man",
}
IRREGULAR = {"mice": "mouse", "wolves": "wolf", "men": "man", "women": "woman", "geese": "goose", "fish": "fish",
             "dwarves": "dwarf", "elves": "elf", "knives": "knife", "llizards": "lizard", "skullz": "skull",
             "haloween": "halloween", "octopi": "octopus", "cacti": "cactus", "thieves": "thief"}


def singular(word):
    if word in IRREGULAR:
        return IRREGULAR[word]
    if len(word) > 4 and word.endswith("ies"):
        return word[:-3] + "y"
    if len(word) > 4 and word.endswith(("ches", "shes", "xes", "sses")):
        return word[:-2]
    if len(word) > 3 and word.endswith("s") and not word.endswith(("ss", "us", "is")):
        return word[:-1]
    return word


def letters_share(line):
    ink = [c for c in line if not c.isspace()]
    return sum(c.isalnum() for c in ink) / len(ink) if ink else 0.0


def clean(text):
    """Returns the drawing as trimmed lines, or None when it is not a drawing that fits the scene."""
    text = text.replace("\r", "").replace("\t", "    ")
    if any(ord(c) > 126 or (ord(c) < 32 and c != "\n") for c in text):
        return None
    lines = [line.rstrip() for line in text.split("\n")]
    while lines and not lines[0].strip():
        lines.pop(0)
    while lines and not lines[-1].strip():
        lines.pop()
    # A caption above or below the drawing ("Puff the dragon") is not part of it.
    for _ in range(2):
        if len(lines) > 3 and letters_share(lines[0]) > 0.8 and len(lines[0].split()) <= 6 and not lines[1].strip():
            lines = lines[2:]
        if len(lines) > 3 and letters_share(lines[-1]) > 0.8 and len(lines[-1].split()) <= 6 and not lines[-2].strip():
            lines = lines[:-2]
    if not MIN_LINES <= len(lines) <= MAX_LINES:
        return None
    if any(not line.strip() for line in lines):
        return None  # a gap means two things were glued together or a caption is left
    indent = min(len(line) - len(line.lstrip()) for line in lines)
    lines = [line[indent:] for line in lines]
    width = max(len(line) for line in lines)
    if not MIN_WIDTH <= width <= MAX_WIDTH:
        return None
    ink = [c for line in lines for c in line if c != " "]
    if len(ink) < MIN_INK:
        return None
    if sum(c.isalnum() for c in ink) / len(ink) > 0.35:
        return None  # mostly letters: prose, a word in a fancy font, or a table
    if sum(1 for line in lines if letters_share(line) > 0.75 and len(line.split()) >= 3) >= 2:
        return None  # several sentences
    if len(set(ink)) < 5:
        return None  # a pattern or a shaded block, not a line drawing
    if re.search(r"https?:|www\.|@[a-z0-9-]+\.[a-z]{2,}", "\n".join(lines), re.I):
        return None
    return lines


def main():
    import pyarrow.parquet as pq

    source = sys.argv[1]
    target = sys.argv[2] if len(sys.argv) > 2 else "art-pack"
    files = sorted(glob.glob(os.path.join(source, "*.parquet")))
    if not files:
        sys.exit("No .parquet files found in " + source)
    columns = ["text", "labels", "nsfw", "kind", "sha1", "artist", "collection"]
    seen = set()
    pieces = []
    for file in files:
        for row in pq.read_table(file, columns=columns).to_pylist():
            if row["nsfw"] or row["kind"] != "art" or not row["labels"] or row["sha1"] in seen:
                continue
            raw = {label.lower() for label in row["labels"]}
            if raw & UNWANTED:
                continue
            lines = clean(row["text"])
            if lines is None:
                continue
            body = "\n".join(lines)
            if body in seen:
                continue
            labels = sorted({singular(label) for label in raw if label.isalpha() and len(label) >= 3}
                            - VAGUE - {singular(v) for v in VAGUE})
            if not labels:
                continue
            seen.add(row["sha1"])
            seen.add(body)
            pieces.append({"id": len(pieces) + 1, "labels": labels, "lines": lines,
                           "collection": row["collection"] or "", "artist": row["artist"] or ""})
    os.makedirs(target, exist_ok=True)
    pack = {
        "source": "The ASCII Art Emporium (labelled), https://huggingface.co/datasets/Csplk/The.ASCII.Art.Emporium.labelled",
        "license": "CC BY-NC-SA 4.0. The drawings belong to their artists; signatures are kept inside the art.",
        "pieces": pieces,
    }
    with open(os.path.join(target, "pack.json"), "w", encoding="utf-8", newline="\n") as out:
        json.dump(pack, out, ensure_ascii=True, separators=(",", ":"))
    with open(os.path.join(target, "README.md"), "w", encoding="utf-8", newline="\n") as out:
        out.write("# Local art pack\n\n"
                  f"{len(pieces)} hand-drawn ASCII pieces taken from "
                  "[The ASCII Art Emporium (labelled)](https://huggingface.co/datasets/Csplk/The.ASCII.Art.Emporium.labelled), "
                  "a mirror of ascii.mozz.us.\n\n"
                  "Licence: CC BY-NC-SA 4.0 (non-commercial, credit, same licence). The drawings belong to the artists "
                  "who made them; their initials are part of the art and must stay.\n\n"
                  "This folder is built by `tools/build_art_pack.py`, is used only on this machine and is not part of "
                  "the repository. Delete a piece from `pack.json`, or the whole folder, at any time: the game then "
                  "falls back to its own art library.\n")
    counts = collections.Counter(label for piece in pieces for label in piece["labels"])
    print(len(pieces), "pieces,", len(counts), "subjects")
    print("most common:", ", ".join(f"{label} {n}" for label, n in counts.most_common(60)))


if __name__ == "__main__":
    main()
