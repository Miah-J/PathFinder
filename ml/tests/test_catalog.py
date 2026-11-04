"""Tests for export_catalog.py: the app's skill catalog and the common_skills in careers.json, both generated from the
shipped model bundle (models/pathfinder_model.joblib, trained by this team - joblib is pickle, never load anyone else's).
Run from ml/:  .venv/Scripts/python -m pytest tests/test_catalog.py -v
"""
import json
import os
import re
import shutil
import sys

import joblib
import pytest

ML_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ML_DIR)

import export_catalog
from features import QUESTION_COLS

MODEL_PATH = os.path.join(ML_DIR, "models", "pathfinder_model.joblib")
LABELS_PATH = os.path.join(ML_DIR, "catalog_labels.json")
ASSETS_DIR = os.path.join(os.path.dirname(ML_DIR), "app", "src", "main", "assets")
CATALOG_PATH = os.path.join(ASSETS_DIR, "skill_catalog.json")
CAREERS_PATH = os.path.join(ASSETS_DIR, "careers.json")

CATEGORY_KEYS = ["lang", "db", "plat", "fw"]
CATEGORY_QUESTIONS = {
    "lang": ["LanguageHaveWorkedWith"],
    "db": ["DatabaseHaveWorkedWith"],
    "plat": ["PlatformHaveWorkedWith"],
    "fw": ["WebframeHaveWorkedWith", "MiscTechHaveWorkedWith"],
}


def read_json(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


@pytest.fixture(scope="module")
def bundle():
    return joblib.load(MODEL_PATH)


@pytest.fixture(scope="module")
def catalog():
    return read_json(CATALOG_PATH)


@pytest.fixture(scope="module")
def labels():
    return read_json(LABELS_PATH)


@pytest.fixture(scope="module")
def options(catalog):
    return [o for c in catalog["categories"] for o in c["options"]]


def skill_columns(bundle):
    return [c for c in bundle["columns"] if c.split("_", 1)[0] in QUESTION_COLS]


def test_catalog_covers_every_skill_column(bundle, options):
    pairs = [(o["name"], col) for o in options for col in o["columns"]]
    assert len(pairs) == len(set(pairs))                      # no pair listed twice
    expected = {(c.split("_", 1)[1], c.split("_", 1)[0]) for c in skill_columns(bundle)}
    assert set(pairs) == expected                              # no column missing, none invented
    names = [o["name"] for o in options]
    assert len(names) == len(set(names))                       # a name is listed once, whatever its columns


def test_option_columns_cover_shared_names(catalog):
    by_key = {c["key"]: c for c in catalog["categories"]}
    supabase = [o for o in by_key["db"]["options"] if o["name"] == "Supabase"]
    assert len(supabase) == 1
    assert supabase[0]["columns"] == ["DatabaseHaveWorkedWith", "PlatformHaveWorkedWith"]
    assert all(o["name"] != "Supabase" for o in by_key["plat"]["options"])   # listed once, in the first category


def test_labels_and_aliases_reference_real_options(labels, options):
    names = {o["name"] for o in options}
    assert labels, "catalog_labels.json is empty"
    assert set(labels) <= names, f"unknown survey names: {sorted(set(labels) - names)}"
    for name, entry in labels.items():
        assert set(entry) <= {"label", "aliases"}, f"{name}: unexpected keys {sorted(entry)}"


def test_labels_are_short(labels, options):
    for name, entry in labels.items():
        if "label" in entry:
            assert len(entry["label"]) <= export_catalog.MAX_LABEL, f"{name} -> {entry['label']!r}"
    for o in options:
        assert len(o.get("label", o["name"])) <= export_catalog.MAX_LABEL, f"{o['name']!r} needs a short label"


def test_aliases_are_unique(labels, options):
    seen = {}
    for name, entry in labels.items():
        for alias in entry.get("aliases", []):
            assert alias not in seen, f"{alias!r} points at both {seen[alias]!r} and {name!r}"
            seen[alias] = name
    names_lower = {o["name"].lower() for o in options}
    for alias, name in seen.items():
        assert alias == alias.lower() and alias.strip() == alias and alias, f"{alias!r} must be lower-case"
        assert alias not in names_lower, f"{alias!r} (alias of {name!r}) is another option's name"


def test_catalog_omits_redundant_label_and_empty_aliases(options):
    for o in options:
        assert o.get("label") != o["name"], o["name"]
        assert o.get("aliases", ["x"]), f"{o['name']}: empty aliases should be omitted"
        assert o["columns"], o["name"]


def test_categories_popular_first(bundle, catalog):
    assert [c["key"] for c in catalog["categories"]] == CATEGORY_KEYS
    counts = bundle["option_counts"]
    for category in catalog["categories"]:
        questions = CATEGORY_QUESTIONS[category["key"]]
        popularity = [sum(counts[q].get(o["name"], 0) for q in questions) for o in category["options"]]
        assert all(p > 0 for p in popularity), category["key"]
        assert popularity == sorted(popularity, reverse=True), f"{category['key']} is not ordered by popularity"
    assert catalog["categories"][0]["options"][0]["name"] == "JavaScript"


def test_catalog_records_the_model_it_came_from(bundle, catalog):
    assert catalog["model_version"] == bundle["meta"]["model_version"]
    assert catalog["train_rows"] == bundle["meta"]["train_rows"]


def test_careers_labels_equal_model_classes(bundle):
    careers = read_json(CAREERS_PATH)
    assert sorted(f["label"] for f in careers["families"]) == sorted(bundle["classes"])


def test_common_skills_are_catalog_options(options):
    names = {o["name"] for o in options}
    for family in read_json(CAREERS_PATH)["families"]:
        skills = family["common_skills"]
        assert 1 <= len(skills) <= 10, family["label"]
        assert len(skills) == len(set(skills)), family["label"]
        assert set(skills) <= names, f"{family['label']}: not in the catalog: {sorted(set(skills) - names)}"


def test_common_skills_follow_the_lift_rule(bundle):
    careers = read_json(CAREERS_PATH)
    for family in careers["families"]:
        label = family["label"]
        share = bundle["family_share"].loc[label]
        lift = bundle["lift"].loc[label]
        eligible = {c.split("_", 1)[1] for c in share.index if share[c] >= 0.15}
        assert set(family["common_skills"]) <= eligible, label
        # ranked by lift, best first (a name under two columns takes its best lift)
        best = {}
        for c in lift.index:
            if share[c] >= 0.15:
                name = c.split("_", 1)[1]
                best[name] = max(best.get(name, float("-inf")), lift[c])
        ranked = [best[n] for n in family["common_skills"]]
        assert ranked == sorted(ranked, reverse=True), label
        assert len(family["common_skills"]) == min(10, len(best)), label


def test_generated_files_are_current(bundle, labels, catalog):
    """The committed JSON must be what the generator makes from the committed bundle (re-run export_catalog.py)."""
    assert catalog == export_catalog.build_catalog(bundle, labels)
    with open(CATALOG_PATH, encoding="utf-8", newline="") as f:
        raw = f.read().replace("\r\n", "\n")                  # git on Windows may check the file out with CRLF
    assert raw == export_catalog.render_json(catalog) and raw.endswith("}\n")
    with open(CAREERS_PATH, encoding="utf-8", newline="") as f:
        careers_text = f.read()
    assert export_catalog.rewrite_common_skills(careers_text, bundle) == careers_text


def test_unknown_label_key_fails_loudly(bundle):
    with pytest.raises(ValueError, match="Pythn"):
        export_catalog.build_catalog(bundle, {"Pythn": {"aliases": ["py"]}})


def test_rewrite_touches_only_common_skills(bundle):
    with open(CAREERS_PATH, encoding="utf-8", newline="") as f:
        text = f.read()
    # start from the old hand-written lists so the rewrite has something to change
    old = re.sub(r'("common_skills":\s*)\[[^\]]*\]', r'\1["Python"]', text)
    assert old != text
    new = export_catalog.rewrite_common_skills(old, bundle)
    assert new == text
    strip = lambda t: re.sub(r'"common_skills":\s*\[[^\]]*\]', '"common_skills": []', t)
    assert strip(old) == strip(new)                            # every other byte, including line endings, unchanged


def test_command_line_writes_both_files(tmp_path, capsys):
    app = tmp_path / "app"
    assets = app / "src" / "main" / "assets"
    assets.mkdir(parents=True)
    shutil.copy(CAREERS_PATH, assets / "careers.json")
    export_catalog.main(["--model", MODEL_PATH, "--app", str(app)])
    assert read_json(assets / "skill_catalog.json") == read_json(CATALOG_PATH)
    assert (assets / "careers.json").read_bytes() == open(CAREERS_PATH, "rb").read()
    out = capsys.readouterr().out.splitlines()
    # every note in the committed careers.json belongs to a listed skill (tests/test_careers_content.py)
    assert "gap_notes: every key is still in its family's common_skills" in out
    assert export_catalog.dropped_gap_notes(read_json(CAREERS_PATH)) == {}

    # a note whose skill has left common_skills is reported by family (and "every key is still ..." is not printed)
    path = assets / "careers.json"
    path.write_bytes(path.read_bytes().replace(b'"gap_notes": {', b'"gap_notes": {"Rust": "A stray note", ', 1))
    export_catalog.main(["--model", MODEL_PATH, "--app", str(app)])
    out = capsys.readouterr().out.splitlines()
    assert not any(line.startswith("gap_notes: every key is still") for line in out)
    dropped = [line for line in out if line.startswith("gap_notes keys no longer in common_skills")]
    assert dropped == ["gap_notes keys no longer in common_skills (Data/AI): Rust"]


def test_dropped_gap_notes_lists_only_the_missing_keys():
    careers = {"families": [
        {"label": "A", "common_skills": ["Python", "R"], "gap_notes": {"Python": "x", "Go": "y", "Rust": "z"}},
        {"label": "B", "common_skills": ["Kotlin"], "gap_notes": {"Kotlin": "x"}},      # every note still has its skill
        {"label": "C", "common_skills": ["Java"]},                                      # no gap_notes at all
    ]}
    assert export_catalog.dropped_gap_notes(careers) == {"A": ["Go", "Rust"]}
    assert export_catalog.dropped_gap_notes({"families": careers["families"][1:]}) == {}
