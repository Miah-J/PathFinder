"""Generate the app's skill catalog (and the common_skills in careers.json) from the shipped model bundle.

The app must offer exactly the options the model knows, spelled exactly as the survey spells them. So nothing in the
app retypes option names: this script reads them from the bundle and writes

  app/src/main/assets/skill_catalog.json   the options per category (most popular first), with optional short labels
                                           and search aliases taken from catalog_labels.json
  app/src/main/assets/careers.json         only each family's "common_skills" array is rewritten; every other byte
                                           (labels, names, descriptions, roles, gap_notes, line endings) is kept

Run from ml/:
  python export_catalog.py --model models/pathfinder_model.joblib --app ../app

Only load a bundle this team trained: joblib is pickle, and loading someone else's file can run their code.
"""
import argparse
import json
import math
import os
import re

import joblib

from features import QUESTION_COLS

MAX_LABEL = 24        # longest chip label that stays readable
MIN_SHARE = 0.15      # an option is "common" in a family when at least this share of the family ticked it
TOP_SKILLS = 10       # common_skills per family

# (category key, questions whose options it lists). An option name asked under two questions is listed once, in the
# first category (in this order) that has it, with every column it belongs to, so the app sends it under each one.
CATEGORIES = [
    ("lang", ["LanguageHaveWorkedWith"]),
    ("db", ["DatabaseHaveWorkedWith"]),
    ("plat", ["PlatformHaveWorkedWith"]),
    ("fw", ["WebframeHaveWorkedWith", "MiscTechHaveWorkedWith"]),
]

LABELS_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "catalog_labels.json")


def split_column(column):
    """'LanguageHaveWorkedWith_Python' -> ('LanguageHaveWorkedWith', 'Python'). Question names hold no underscore."""
    question, _, option = column.partition("_")
    return question, option


def skill_pairs(bundle):
    """(question, option name) for every skill column of the model, in the bundle's column order."""
    return [split_column(c) for c in bundle["columns"] if split_column(c)[0] in QUESTION_COLS]


def check_labels(labels, names):
    """Reject a labels file that would silently not apply: unknown keys, long labels, clashing or malformed aliases."""
    unknown = sorted(set(labels) - set(names))
    if unknown:
        raise ValueError(f"catalog_labels.json names options the model does not have: {unknown}")
    names_lower = {n.lower() for n in names}
    owner = {}
    for name, entry in labels.items():
        label = entry.get("label")
        if label is not None and not 0 < len(label) <= MAX_LABEL:
            raise ValueError(f"label for {name!r} must be 1-{MAX_LABEL} characters: {label!r}")
        for alias in entry.get("aliases", []):
            if not alias or alias != alias.lower() or alias != alias.strip():
                raise ValueError(f"alias {alias!r} of {name!r} must be lower-case and trimmed")
            if alias in names_lower:
                raise ValueError(f"alias {alias!r} of {name!r} is another option's name")
            if alias in owner:
                raise ValueError(f"alias {alias!r} points at both {owner[alias]!r} and {name!r}")
            owner[alias] = name


def build_catalog(bundle, labels=None):
    """The catalog dict written to skill_catalog.json (see the module docstring for the rules)."""
    labels = labels or {}
    order = {q: i for i, q in enumerate(QUESTION_COLS)}
    questions_of = {}                                           # option name -> questions it is asked under
    for question, option in skill_pairs(bundle):
        questions_of.setdefault(option, []).append(question)
    for questions in questions_of.values():
        questions.sort(key=order.__getitem__)
    check_labels(labels, questions_of)
    listed = {q for _, qs in CATEGORIES for q in qs}
    missing = {q for qs in questions_of.values() for q in qs} - listed
    if missing:
        raise ValueError(f"no catalog category for the questions {sorted(missing)}")

    counts = bundle["option_counts"]
    categories, placed = [], set()
    for key, questions in CATEGORIES:
        names = [n for n, qs in questions_of.items() if n not in placed and set(qs) & set(questions)]
        popularity = {n: sum(counts[q].get(n, 0) for q in questions) for n in names}
        options = []
        for name in sorted(names, key=lambda n: (-popularity[n], n)):
            option = {"name": name}
            entry = labels.get(name, {})
            if entry.get("label") and entry["label"] != name:
                option["label"] = entry["label"]
            if entry.get("aliases"):
                option["aliases"] = list(entry["aliases"])
            option["columns"] = questions_of[name]
            options.append(option)
        placed.update(names)
        categories.append({"key": key, "options": options})
    meta = bundle["meta"]
    return {"model_version": meta["model_version"], "train_rows": meta["train_rows"], "categories": categories}


def render_json(data):
    """Stable text form: UTF-8 (curly apostrophes kept), 2-space indent, LF line endings, trailing newline."""
    return json.dumps(data, indent=2, ensure_ascii=False) + "\n"


def common_skills(bundle, family, top=TOP_SKILLS, min_share=MIN_SHARE):
    """Top options by lift among those at least min_share of the family used (lift: nanmean over the rows asked)."""
    share, lift = bundle["family_share"].loc[family], bundle["lift"].loc[family]
    ranked = sorted(
        ((lift[c], split_column(c)[1]) for c in lift.index
         if split_column(c)[0] in QUESTION_COLS and share[c] >= min_share and not math.isnan(lift[c])),
        key=lambda t: (-t[0], t[1]))
    names = []
    for _, name in ranked:                                      # a name under two columns counts once, at its best lift
        if name not in names:
            names.append(name)
    return names[:top]


COMMON_SKILLS_ARRAY = re.compile(r'("common_skills"\s*:\s*)\[(?:\s*"(?:[^"\\]|\\.)*"\s*,?)*\s*\]')


def rewrite_common_skills(text, bundle):
    """careers.json text with each family's common_skills array replaced; every other character is left alone."""
    families = [f["label"] for f in json.loads(text)["families"]]
    unknown = sorted(set(families) - set(bundle["classes"]))
    if unknown:
        raise ValueError(f"careers.json has families the model does not return: {unknown}")
    for family in families:
        label = re.search(r'"label"\s*:\s*' + re.escape(json.dumps(family)), text)
        array = COMMON_SKILLS_ARRAY.search(text, label.end())
        if array is None:
            raise ValueError(f"no common_skills array after the label {family!r}")
        new = json.dumps(common_skills(bundle, family), ensure_ascii=False)
        text = text[:array.start()] + array.group(1) + new + text[array.end():]
    return text


def dropped_gap_notes(careers):
    """{family label: gap_notes keys that are no longer in that family's common_skills}."""
    out = {}
    for family in careers["families"]:
        dropped = [k for k in family.get("gap_notes", {}) if k not in family["common_skills"]]
        if dropped:
            out[family["label"]] = dropped
    return out


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--model", required=True, help="model bundle, e.g. models/pathfinder_model.joblib")
    parser.add_argument("--app", required=True, help="the Android module folder, e.g. ../app")
    parser.add_argument("--labels", default=LABELS_FILE, help="hand-maintained short labels and aliases")
    args = parser.parse_args(argv)

    bundle = joblib.load(args.model)                            # our own bundle, see the module docstring
    with open(args.labels, encoding="utf-8") as f:
        labels = json.load(f)
    assets = os.path.join(args.app, "src", "main", "assets")
    catalog = build_catalog(bundle, labels)
    with open(os.path.join(assets, "skill_catalog.json"), "w", encoding="utf-8", newline="\n") as f:
        f.write(render_json(catalog))

    careers_path = os.path.join(assets, "careers.json")
    with open(careers_path, encoding="utf-8", newline="") as f:  # newline="" keeps the file's own line endings
        before = f.read()
    after = rewrite_common_skills(before, bundle)
    if after != before:
        with open(careers_path, "w", encoding="utf-8", newline="") as f:
            f.write(after)

    print(f"model {catalog['model_version']} ({catalog['train_rows']} training rows)")
    for category in catalog["categories"]:
        print(f"  {category['key']:<5}{len(category['options'])} options")
    shared = [o["name"] for c in catalog["categories"] for o in c["options"] if len(o["columns"]) > 1]
    print(f"  asked under more than one question: {', '.join(shared) or 'none'}")
    careers = json.loads(after)
    for family in careers["families"]:
        print(f"  {family['label']}: {', '.join(family['common_skills'])}")
    dropped = dropped_gap_notes(careers)
    if dropped:
        for family, keys in dropped.items():
            print(f"gap_notes keys no longer in common_skills ({family}): {', '.join(keys)}")
    else:
        print("gap_notes: every key is still in its family's common_skills")


if __name__ == "__main__":
    main()
