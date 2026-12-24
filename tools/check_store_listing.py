"""Checks that the texts in docs/store/listing.md fit Google Play's limits."""
import pathlib
import re
import sys

LIMITS = {"title": 30, "short": 80, "full": 4000, "notes": 500}
LISTING = pathlib.Path(__file__).resolve().parent.parent / "docs/store/listing.md"


def main():
    text = LISTING.read_text(encoding="utf-8")
    blocks = dict(re.findall(r"```text (\w+)\n(.*?)\n```", text, re.S))
    problems = [f"no {name} text" for name in LIMITS if name not in blocks]
    for name, block in blocks.items():
        print(f"{name}: {len(block)} of {LIMITS[name]}")
        if len(block) > LIMITS[name]:
            problems.append(f"{name} is {len(block)} characters, Play takes {LIMITS[name]}")
    for alt in re.findall(r"\| `phone-[^|]*\| ([^|]*?) \|", text):
        if len(alt) > 140:
            problems.append(f"alt text over 140 characters: {alt}")
    if problems:
        sys.exit("\n".join(problems))


if __name__ == "__main__":
    main()
