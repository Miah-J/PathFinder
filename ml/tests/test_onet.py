"""Tests for onet_demand.py: the "in_demand" lists in careers.json, taken from O*NET 31.0 Software Skills (Hot Technology
or In Demand) for each family's occupations and matched to the app's skill catalog.
The O*NET file is not in the repository (ml/onet/ is gitignored); tests that need it are skipped without it.
Run from ml/:  .venv/Scripts/python -m pytest tests/test_onet.py -v
"""
import json
import os
import sys

import pytest

ML_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ML_DIR)

import onet_demand
from features import FAMILIES

ASSETS_DIR = os.path.join(os.path.dirname(ML_DIR), "app", "src", "main", "assets")
CATALOG_PATH = os.path.join(ASSETS_DIR, "skill_catalog.json")
CAREERS_PATH = os.path.join(ASSETS_DIR, "careers.json")
ONET_PATH = os.path.join(ML_DIR, "onet", "Software Skills.txt")
needs_onet = pytest.mark.skipif(not os.path.exists(ONET_PATH), reason="O*NET Software Skills.txt not downloaded")

HEADER = "O*NET-SOC Code\tWorkplace Example\tElement ID\tElement Name\tHot Technology\tIn Demand\n"


def read_json(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def catalog_names():
    return [o["name"] for c in read_json(CATALOG_PATH)["categories"] for o in c["options"]]


def write_onet(tmp_path, rows):
    path = tmp_path / "Software Skills.txt"
    path.write_text(HEADER + "".join("\t".join(r) + "\n" for r in rows), encoding="utf-8")
    return str(path)


def test_every_family_has_occupation_codes():
    assert set(onet_demand.FAMILY_SOC) == set(FAMILIES)
    assert all(onet_demand.FAMILY_SOC[f] for f in FAMILIES)


def test_flagged_options_of_the_familys_codes_only(tmp_path):
    web = onet_demand.FAMILY_SOC["Web Developer"][0]
    other = "11-1011.00"                                        # chief executives: not a family code
    path = write_onet(tmp_path, [
        (web, "JavaScript", "x", "x", "Y", "N"),                # hot -> in
        (web, "PostgreSQL", "x", "x", "N", "Y"),                # in demand -> in
        (web, "PHP", "x", "x", "N", "N"),                       # neither -> out
        (other, "Python", "x", "x", "Y", "Y"),                  # another occupation -> out
        (web, "Adobe Photoshop", "x", "x", "Y", "Y"),           # not a catalog option -> out
    ])
    demand = onet_demand.in_demand(onet_demand.load_flagged(path), catalog_names())
    assert set(demand["Web Developer"]) == {"JavaScript", "PostgreSQL"}
    assert demand["Data/AI"] == []


def test_names_match_ignoring_case_or_through_the_alias_table(tmp_path):
    web = onet_demand.FAMILY_SOC["Web Developer"][0]
    path = write_onet(tmp_path, [
        (web, "pandas".upper(), "x", "x", "Y", "N"),                       # PANDAS -> Pandas
        (web, "Amazon Web Services AWS software", "x", "x", "Y", "N"),     # alias
        (web, "Hypertext markup language HTML", "x", "x", "Y", "N"),       # two O*NET names, one option
        (web, "Cascading style sheets CSS", "x", "x", "Y", "N"),
    ])
    demand = onet_demand.in_demand(onet_demand.load_flagged(path), catalog_names())["Web Developer"]
    assert demand.count("HTML/CSS") == 1
    assert set(demand) == {"Pandas", "Amazon Web Services (AWS)", "HTML/CSS"}


def test_in_demand_lists_follow_the_catalog_order(tmp_path):
    web = onet_demand.FAMILY_SOC["Web Developer"][0]
    names = catalog_names()
    path = write_onet(tmp_path, [(web, n, "x", "x", "Y", "N") for n in reversed(names[:5])])
    assert onet_demand.in_demand(onet_demand.load_flagged(path), names)["Web Developer"] == names[:5]


def test_in_demand_are_catalog_options():
    names = set(catalog_names())
    for family in read_json(CAREERS_PATH)["families"]:
        assert "in_demand" in family, family["label"]
        assert set(family["in_demand"]) <= names, family["label"]


def test_alias_table_points_at_catalog_options_and_is_needed():
    names = catalog_names()
    lower = {n.lower() for n in names}
    for onet_name, option in onet_demand.ALIASES.items():
        assert option in names, option                           # the app side exists
        assert onet_name.lower() not in lower, onet_name         # an alias that already matches by name is noise


@needs_onet
def test_alias_table_has_no_unmatched_entries():
    flagged = {name for names in onet_demand.load_flagged(ONET_PATH).values() for name in names}
    unmatched = sorted(set(onet_demand.ALIASES) - flagged)
    assert unmatched == [], "aliases for O*NET names that are not flagged for any family code"


CAREERS_SNIPPET = (
    '{\r\n  "families": [\r\n    {\r\n      "label": "Data/AI",\r\n'
    '      "common_skills": ["Python", "R"],\r\n      "gap_notes": { "R": "Statistics" }\r\n    },\r\n'
    '    {\r\n      "label": "Web Developer",\r\n      "common_skills": ["JavaScript"]\r\n    }\r\n  ]\r\n}\r\n')


def test_writing_in_demand_keeps_every_other_byte():
    out = onet_demand.write_in_demand(CAREERS_SNIPPET, {"Data/AI": ["Python"], "Web Developer": []})
    data = json.loads(out)
    assert [f["in_demand"] for f in data["families"]] == [["Python"], []]
    assert '"common_skills": ["Python", "R"],\r\n      "in_demand": ["Python"],\r\n      "gap_notes"' in out
    stripped = out.replace(',\r\n      "in_demand": ["Python"]', "").replace(',\r\n      "in_demand": []', "")
    assert stripped == CAREERS_SNIPPET


def test_writing_in_demand_again_replaces_the_list():
    once = onet_demand.write_in_demand(CAREERS_SNIPPET, {"Data/AI": ["Python"], "Web Developer": []})
    twice = onet_demand.write_in_demand(once, {"Data/AI": ["R", "Python"], "Web Developer": ["JavaScript"]})
    assert [f["in_demand"] for f in json.loads(twice)["families"]] == [["R", "Python"], ["JavaScript"]]
    assert twice.count('"in_demand"') == 2


def test_unknown_family_in_careers_is_an_error():
    with pytest.raises(ValueError):
        onet_demand.write_in_demand(CAREERS_SNIPPET, {"Data/AI": []})
