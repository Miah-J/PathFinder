"""Tests for serve.py (API v2): POST /recommend and GET /health, against the shipped model bundle
(models/pathfinder_model.joblib, trained by this team - joblib is pickle, never load anyone else's).
Run from ml/:  .venv/Scripts/python -m pytest tests/test_api.py -v
"""
import json
import logging
import os
import sys

import numpy as np
import pytest
from fastapi.testclient import TestClient

ML_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ML_DIR)

import serve

LANG, DB, PLAT, FW, MISC, EDU = ("LanguageHaveWorkedWith", "DatabaseHaveWorkedWith", "PlatformHaveWorkedWith",
                                 "WebframeHaveWorkedWith", "MiscTechHaveWorkedWith", "EdLevel")
BACHELOR = "Bachelor’s degree (B.A., B.S., B.Eng., etc.)"  # curly apostrophe, as the survey spells it
FAMILIES = ["Web Developer", "Data/AI", "DevOps/Cloud", "Systems/Embedded", "Mobile Developer", "Game/Graphics"]


@pytest.fixture(scope="module")
def client():
    return TestClient(serve.app)


def post(client, answers, years_code=1):
    return client.post("/recommend", json={"answers": answers, "years_code": years_code})


def encoded(answers, years_code=1):
    """The model row for a request, as a {column name: value} dict, and the ignored names."""
    row, ignored = serve.encode_request(answers, years_code)
    return row.iloc[0].to_dict(), ignored


def test_recommend_returns_six_sorted_families(client):
    answers = {LANG: ["Python", "SQL"], DB: ["PostgreSQL"], PLAT: [], FW: ["Django"], MISC: ["Pandas"],
               EDU: ["Some college/university study without earning a degree"]}
    response = post(client, answers)
    assert response.status_code == 200
    body = response.json()
    assert body["model_version"] == serve.BUNDLE["meta"]["model_version"]
    assert body["ignored"] == []
    recs = body["recommendations"]
    assert sorted(r["career"] for r in recs) == sorted(FAMILIES)
    scores = [r["match_score"] for r in recs]
    assert scores == sorted(scores, reverse=True)
    assert all(0 <= s <= 100 for s in scores)
    assert sum(scores) == pytest.approx(100, abs=0.5)  # probabilities x 100, each rounded to 1 decimal
    chosen = {"Python", "SQL", "PostgreSQL", "Django", "Pandas"}
    for r in recs:
        assert len(r["reasons"]) <= 3
        assert set(r["reasons"]) <= chosen
    # Python/SQL/Pandas/Django resemble Data/AI developers more than any other family's
    top = recs[0]
    assert top["career"] == "Data/AI"
    assert top["reasons"] and set(top["reasons"]) <= {"Python", "SQL", "Pandas"}


def test_unity_and_csharp_profile_ranks_game_first(client):
    """The engine columns are 1 for a request (not NaN, as they are for 2025 respondents), so the model can see Unity."""
    recs = post(client, {LANG: ["C#"], PLAT: ["Unity 3D"], EDU: [BACHELOR]}, years_code=3).json()["recommendations"]
    assert recs[0]["career"] == "Game/Graphics"
    assert recs[0]["match_score"] > 50
    assert "Unity 3D" in recs[0]["reasons"]


def test_reasons_are_the_users_options_with_the_highest_positive_lift(client):
    answers = {LANG: ["Python", "HTML/CSS", "Rust"], PLAT: ["Unity 3D"]}
    recs = post(client, answers).json()["recommendations"]
    lift = serve.LIFT
    for r in recs:
        values = {name: lift.loc[r["career"], f"{q}_{name}"]
                  for q, name in [(LANG, "Python"), (LANG, "HTML/CSS"), (LANG, "Rust"), (PLAT, "Unity 3D")]}
        expected = [n for n, v in sorted(values.items(), key=lambda kv: (-kv[1], kv[0])) if v > 0][:3]
        assert r["reasons"] == expected


def test_unknown_options_are_reported_not_fatal(client):
    answers = {LANG: ["Python", "Bash/Shell", "Klingon", "Bash/Shell"],         # old spelling; made-up; repeated
               DB: ["Supabase", "Python"],                                      # Python is not a database option
               "ToolsTechHaveWorkedWith": ["Docker"],                           # a question the model no longer has
               EDU: ["Something else"]}                                         # older wording, not a model value
    response = post(client, answers)
    assert response.status_code == 200
    body = response.json()
    assert body["ignored"] == ["Bash/Shell", "Klingon", "Python", "Docker", "Something else"]
    assert len(body["recommendations"]) == 6


def test_option_names_are_matched_exactly(client):
    """Names are case-sensitive survey strings; the old-year aliases used in training do not apply to requests."""
    assert encoded({LANG: ["python"]})[1] == ["python"]
    assert encoded({LANG: ["Bash/Shell (all shells)"]})[1] == []
    assert encoded({LANG: ["Bash/Shell"]})[1] == ["Bash/Shell"]


def test_encode_request_sets_expected_columns():
    answers = {LANG: ["Python"], DB: ["Supabase"], PLAT: ["Supabase"], MISC: ["Flutter"], EDU: ["Other (please specify):"]}
    row, ignored = encoded(answers, years_code=75)
    assert ignored == []
    on = {"LanguageHaveWorkedWith_Python", "DatabaseHaveWorkedWith_Supabase", "PlatformHaveWorkedWith_Supabase",
          "MiscTechHaveWorkedWith_Flutter", "EdLevel_Other (please specify):"}
    assert {c for c, v in row.items() if v == 1 and c != "YearsCode"} == on
    assert row["YearsCode"] == 50                                  # clipped from 75
    assert set(row) == set(serve.COLUMNS)

    # Every option is "asked": 0, never NaN - including the libraries and engines the 2025 survey did not ask about.
    assert not any(np.isnan(v) for v in row.values())
    assert all(v in (0, 1) for c, v in row.items() if c != "YearsCode")
    assert row["MiscTechHaveWorkedWith_Pandas"] == 0
    assert row["PlatformHaveWorkedWith_Unity 3D"] == 0
    assert row["PlatformHaveWorkedWith_Unreal Engine"] == 0


def test_encode_request_returns_one_row_in_bundle_column_order():
    row, _ = serve.encode_request({LANG: ["Python"]}, 2)
    assert list(row.columns) == list(serve.COLUMNS)
    assert row.shape == (1, 266)
    assert row["YearsCode"].iloc[0] == 2


def test_an_option_is_only_set_under_the_question_it_was_sent_under():
    row, ignored = encoded({DB: ["Supabase"]})
    assert row["DatabaseHaveWorkedWith_Supabase"] == 1
    assert row["PlatformHaveWorkedWith_Supabase"] == 0
    assert ignored == []


def test_missing_education_uses_unknown(client):
    for answers in ({LANG: ["Python"]}, {LANG: ["Python"], EDU: []}, {LANG: ["Python"], EDU: [""]}):
        row, ignored = encoded(answers)
        assert row["EdLevel_Unknown"] == 1
        assert sum(v for c, v in row.items() if c.startswith("EdLevel_")) == 1
        assert ignored == []
        assert post(client, answers).status_code == 200


def test_unrecognised_education_is_ignored_and_counts_as_unknown():
    row, ignored = encoded({EDU: ["Wizard school"]})
    assert ignored == ["Wizard school"]
    assert row["EdLevel_Unknown"] == 1
    assert sum(v for c, v in row.items() if c.startswith("EdLevel_")) == 1


def test_only_the_first_education_answer_counts():
    row, ignored = encoded({EDU: [BACHELOR, "Other (please specify):"]})
    assert row[f"EdLevel_{BACHELOR}"] == 1
    assert row["EdLevel_Other (please specify):"] == 0
    assert ignored == ["Other (please specify):"]


def test_every_education_value_the_model_has_is_accepted():
    values = [c[len("EdLevel_"):] for c in serve.COLUMNS if c.startswith("EdLevel_")]
    assert len(values) == 9
    for value in values:
        row, ignored = encoded({EDU: [value]})
        assert ignored == []
        assert row[f"EdLevel_{value}"] == 1


def test_health_reports_version_and_train_rows(client):
    response = client.get("/health")
    assert response.status_code == 200
    meta = serve.BUNDLE["meta"]
    assert response.json() == {"ok": True, "model_version": meta["model_version"], "classes": serve.BUNDLE["classes"],
                               "train_rows": meta["train_rows"]}
    assert response.json()["model_version"] == "2026-10-13-hgb-sqrt-2023-25-allq"
    assert response.json()["train_rows"] == 120450
    assert sorted(response.json()["classes"]) == sorted(FAMILIES)


def test_careers_json_labels_equal_the_api_classes(client):
    path = os.path.join(os.path.dirname(ML_DIR), "app", "src", "main", "assets", "careers.json")
    with open(path, encoding="utf-8") as f:
        labels = [family["label"] for family in json.load(f)["families"]]
    assert sorted(labels) == sorted(client.get("/health").json()["classes"])
    assert sorted(r["career"] for r in post(client, {LANG: ["Python"]}).json()["recommendations"]) == sorted(labels)


def test_rejects_oversized_request(client):
    many = [f"Option {i}" for i in range(301)]
    assert post(client, {LANG: many}).status_code == 422
    assert post(client, {LANG: many[:150], DB: many[150:]}).status_code == 422          # the limit is on the total
    assert post(client, {LANG: ["x" * 201]}).status_code == 422
    assert post(client, {EDU: ["x" * 201]}).status_code == 422
    assert post(client, {LANG: ["Python"]}, years_code=61).status_code == 422
    assert post(client, {LANG: ["Python"]}, years_code=-1).status_code == 422
    assert client.post("/recommend", json={"answers": {LANG: "Python"}, "years_code": 1}).status_code == 422
    assert client.post("/recommend", json={"years_code": 1}).status_code == 422


def test_request_at_the_limits_is_accepted(client):
    body = post(client, {LANG: [f"Option {i}" for i in range(300)]}, years_code=60)
    assert body.status_code == 200
    assert len(body.json()["ignored"]) == 300
    assert post(client, {LANG: ["x" * 200]}, years_code=0).status_code == 200


def test_years_between_50_and_60_are_accepted_and_clipped(client):
    assert post(client, {LANG: ["Python"]}, years_code=55).status_code == 200
    row, _ = serve.encode_request({LANG: ["Python"]}, 55)
    assert row["YearsCode"].iloc[0] == 50


def test_not_a_number_years_is_rejected(client):
    response = client.post("/recommend", content='{"answers": {}, "years_code": NaN}',
                           headers={"Content-Type": "application/json"})
    assert response.status_code == 422


def test_a_422_does_not_echo_the_answers_back(client):
    response = post(client, {LANG: ["SECRET-" + "x" * 300]})
    assert response.status_code == 422
    assert "SECRET" not in response.text
    detail = response.json()["detail"]
    assert detail and all(set(d) == {"loc", "msg", "type"} for d in detail)


def test_request_body_is_never_logged(client, caplog):
    marker = "A-DISTINCTIVE-SKILL-NAME"
    with caplog.at_level(logging.DEBUG):
        post(client, {LANG: [marker]})
        post(client, {LANG: [marker * 30]})                                   # a 422 as well as a 200
    assert marker not in caplog.text


def test_default_model_path_does_not_depend_on_the_working_directory(tmp_path, monkeypatch):
    monkeypatch.delenv("PATHFINDER_MODEL", raising=False)
    monkeypatch.chdir(tmp_path)
    path = serve.model_path()
    assert os.path.isabs(path) and os.path.isfile(path)
    assert os.path.normpath(path) == os.path.normpath(os.path.join(ML_DIR, "models", "pathfinder_model.joblib"))
    monkeypatch.setenv("PATHFINDER_MODEL", "elsewhere.joblib")
    assert serve.model_path() == "elsewhere.joblib"
