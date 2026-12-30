"""Trim a recorded baseline profile before it is committed.

The recorder writes one line for every Compose method the app ran, tens of thousands of them. The Compose libraries
ship rules of their own, which the build merges in, so a line those rules already cover adds nothing. This drops such
lines and keeps everything else. Build :app:assemblePlayNonMinifiedBenchmark first: it writes the merged rules read here.

    python tools/trim_baseline_profile.py recorded-baseline-prof.txt
"""
import argparse
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OWN = ROOT / "app/src/play/baselineProfiles/baseline-prof.txt"
MERGED = ROOT / ("app/build/intermediates/merged_art_profile/playNonMinifiedBenchmark/"
                 "mergePlayNonMinifiedBenchmarkArtProfile/baseline-prof.txt")
COMPOSE = "Landroidx/compose"
WILDCARDS = {"**": ".*", "*": "[^/;]*", "?": "[^/;]"}


def rules(path):
    lines = (line.strip() for line in path.read_text(encoding="utf-8").splitlines())
    return [line for line in lines if line and not line.startswith("#")]


def split(rule):
    """The flags (H, S and P) and the class or method they apply to."""
    flags, target = re.match(r"([HSP]*)(.*)", rule).groups()
    return set(flags), target


def pattern(target):
    parts = re.split(r"(\*\*|\*|\?)", target)
    return re.compile("".join(WILDCARDS.get(part, re.escape(part)) for part in parts))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("recorded", type=Path)
    recorded = rules(parser.parse_args().recorded)

    # The merged file also holds the app's own current rules, which are about to be replaced.
    own = set(rules(OWN))
    exact, wild = {}, {}
    for rule in rules(MERGED):
        flags, target = split(rule)
        if rule in own or not target.startswith(COMPOSE):
            continue
        if re.search(r"[*?]", target):
            folder = re.split(r"[*?]", target)[0].rpartition("/")[0]
            wild.setdefault(folder, []).append((pattern(target), flags))
        else:
            exact.setdefault(target, set()).update(flags)

    def covered(rule):
        flags, target = split(rule)
        if not target.startswith(COMPOSE):
            return False
        found = [exact[target]] if target in exact else []
        parts = target.split(";")[0].split("/")
        for end in range(1, len(parts) + 1):
            found += [has for regex, has in wild.get("/".join(parts[:end]), []) if regex.fullmatch(target)]
        return bool(found) and flags <= set().union(*found)

    kept = [rule for rule in recorded if not covered(rule)]
    if len(kept) == len(recorded):
        raise SystemExit(f"Nothing trimmed from {len(recorded)} rules: is {MERGED} from a current build?")
    OWN.write_text("\n".join(kept) + "\n", encoding="utf-8")
    print(f"Kept {len(kept)} of {len(recorded)} rules in {OWN.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
