"""Checks on the hand-written gap_notes in careers.json, which export_catalog.py does not write.
After a retrain the generator rewrites each family's common_skills, so a skill new to a family needs its note by hand.
Career family's "Skills to build next" shows the note under each missing skill, or only a generic line without one.
Run from ml/:  .venv/Scripts/python -m pytest tests/test_careers_content.py -v
"""
import json
import os

ML_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAREERS_PATH = os.path.join(os.path.dirname(ML_DIR), "app", "src", "main", "assets", "careers.json")


def families():
    with open(CAREERS_PATH, encoding="utf-8") as f:
        return json.load(f)["families"]


def test_every_common_skill_has_a_gap_note():
    missing = {}
    for family in families():
        notes = family.get("gap_notes") or {}
        lacking = [s for s in family["common_skills"] if not str(notes.get(s, "")).strip()]
        if lacking:
            missing[family["label"]] = lacking
    assert not missing, f"write a gap_notes entry in careers.json for: {missing}"


def test_no_gap_note_for_a_skill_the_family_no_longer_lists():
    # a note whose skill left common_skills is never shown; export_catalog.py prints these after a retrain
    stray = {}
    for family in families():
        extra = [k for k in (family.get("gap_notes") or {}) if k not in family["common_skills"]]
        if extra:
            stray[family["label"]] = extra
    assert not stray, f"delete these gap_notes entries from careers.json: {stray}"
