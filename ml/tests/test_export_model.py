"""Tests for export_model.py: the PFM1 file, its pure-Python reader, and the companion files for the phone.
They use the committed shipped bundle and synthetic data only (CI has no survey files).
Run from ml/:  .venv/Scripts/python -m pytest tests/test_export_model.py -v
"""
import json
import os
import sys

import joblib
import numpy as np
import pandas as pd
import pytest
from sklearn.ensemble import HistGradientBoostingClassifier

ML = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ML)

import export_model
from export_model import (export_all, family_facts, pfm_predict_proba, pfm_probabilities, random_profile, read_pfm,
                          skill_links, write_pfm)
from features import encode_profile

BUNDLE = joblib.load(os.path.join(ML, "models", "pathfinder_model.joblib"))   # the team's own committed bundle
MODEL, COLUMNS = BUNDLE["model"], list(BUNDLE["columns"])
VERSION = BUNDLE["meta"]["model_version"]
LOG_PRIOR = np.log(np.full(len(MODEL.classes_), 1 / len(MODEL.classes_))).tolist()


@pytest.fixture(scope="module")
def shipped_pfm():
    return read_pfm(write_pfm(MODEL, COLUMNS, VERSION, LOG_PRIOR))


def parity_rows(n=2000, seed=0):
    """Half app-shaped requests (0/1, never NaN), half survey-shaped rows where whole questions are missing."""
    rng = np.random.default_rng(seed)
    app = pd.concat([encode_profile(*random_profile(rng, COLUMNS), COLUMNS)[0] for _ in range(n // 2)],
                    ignore_index=True).to_numpy(dtype=np.float64)
    survey = app.copy()
    questions = sorted({c.partition("_")[0] for c in COLUMNS if c.partition("_")[0].endswith("HaveWorkedWith")})
    for r in range(len(survey)):
        for q in questions:
            if rng.random() < 0.3:
                survey[r, [i for i, c in enumerate(COLUMNS) if c.startswith(q + "_")]] = np.nan
        survey[r, COLUMNS.index("YearsCode")] = rng.uniform(0, 50)
    return np.vstack([app, survey])


def test_the_shipped_model_round_trips_exactly(shipped_pfm):
    X = parity_rows()
    assert len(X) == 2000 and np.isnan(X).any()
    expected = MODEL.predict_proba(pd.DataFrame(X, columns=COLUMNS))
    assert np.abs(pfm_predict_proba(shipped_pfm, X) - expected).max() == 0.0


def test_the_row_by_row_reader_agrees_with_the_vectorised_one(shipped_pfm):
    X = parity_rows(n=40, seed=3)
    expected = MODEL.predict_proba(pd.DataFrame(X, columns=COLUMNS))
    for x, p, q in zip(X, pfm_predict_proba(shipped_pfm, X), expected):
        assert pfm_probabilities(shipped_pfm, list(x)) == list(p) == list(q)


def test_the_file_carries_the_version_classes_and_columns(shipped_pfm):
    assert shipped_pfm["model_version"] == VERSION
    assert shipped_pfm["classes"] == [str(c) for c in MODEL.classes_]
    assert shipped_pfm["columns"] == COLUMNS
    assert (shipped_pfm["temperature"], shipped_pfm["tau"]) == (1.0, 0.0)
    assert len(shipped_pfm["roots"]) == MODEL.n_iter_ * len(MODEL.classes_)


def test_the_shipped_model_file_is_under_one_megabyte():
    assert len(write_pfm(MODEL, COLUMNS, VERSION, LOG_PRIOR)) < 1_000_000


def test_temperature_and_tau_follow_the_scoring_rule(shipped_pfm):
    x = parity_rows(n=2)[0]
    raw = np.log(pfm_probabilities(shipped_pfm, list(x)))        # raw scores up to a constant
    warm = dict(shipped_pfm, temperature=2.0, tau=0.5, log_prior=[0.1 * i for i in range(6)])
    z = raw / 2.0 - 0.5 * np.array(warm["log_prior"])
    expected = np.exp(z - z.max()) / np.exp(z - z.max()).sum()
    assert pfm_probabilities(warm, list(x)) == pytest.approx(expected.tolist(), abs=1e-12)


def test_an_empty_profile_and_unknown_skills_encode_and_score(shipped_pfm):
    for answers in ({}, {"LanguageHaveWorkedWith": ["Not a real skill"], "NotAQuestion": ["Python"]}):
        row, ignored = encode_profile(answers, 0, COLUMNS)
        x = row.to_numpy(dtype=np.float64)
        assert not np.isnan(x).any()
        assert x[0, COLUMNS.index("EdLevel_Unknown")] == 1.0
        p = pfm_predict_proba(shipped_pfm, x)
        assert np.abs(p - MODEL.predict_proba(row)).max() == 0.0 and p.sum() == pytest.approx(1.0)
    assert encode_profile({"LanguageHaveWorkedWith": ["Not a real skill"]}, 0, COLUMNS)[1] == ["Not a real skill"]


def test_a_model_with_a_categorical_split_is_refused():
    rng = np.random.default_rng(0)
    X = pd.DataFrame({"a": rng.integers(0, 4, 300), "b": rng.normal(size=300)})
    y = np.array(["A", "B", "C"])[X["a"].to_numpy() % 3]
    model = HistGradientBoostingClassifier(categorical_features=[0], max_iter=5, random_state=0).fit(X, y)
    with pytest.raises(ValueError, match="categorical split"):
        write_pfm(model, ["a", "b"], "v", [0.0, 0.0, 0.0])


@pytest.mark.parametrize("damage, message", [
    (lambda b: b"PFM2" + b[4:], "wrong magic"),
    (lambda b: b[:len(b) // 2], "truncated"),
    (lambda b: b + b"\x00", "trailing"),
])
def test_a_damaged_file_is_refused_with_a_message(damage, message):
    good = write_pfm(MODEL, COLUMNS, VERSION, LOG_PRIOR)
    with pytest.raises(ValueError, match=message):
        read_pfm(damage(good))


# --- companion files, on a small synthetic model --------------------------------------------------------------

def synthetic(n=1500, seed=1):
    rng = np.random.default_rng(seed)
    skills = ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_SQL", "LanguageHaveWorkedWith_Kotlin",
              "DatabaseHaveWorkedWith_Supabase", "PlatformHaveWorkedWith_Supabase", "MiscTechHaveWorkedWith_NumPy"]
    y = np.array(["Data/AI", "Mobile Developer", "Web Developer"])[rng.integers(0, 3, n)]
    X = pd.DataFrame({c: (rng.random(n) < 0.3).astype(float) for c in skills})
    X.loc[y == "Data/AI", "LanguageHaveWorkedWith_Python"] = (rng.random((y == "Data/AI").sum()) < 0.9).astype(float)
    X.loc[y == "Mobile Developer", "LanguageHaveWorkedWith_Kotlin"] = 1.0
    paired = (rng.random(n) < 0.2).astype(float)          # Rust and Rocket are only ever ticked together
    X["LanguageHaveWorkedWith_Rust"] = paired
    X["WebframeHaveWorkedWith_Rocket"] = paired
    years = np.where(np.arange(n) < n // 2, 2025, 2024)
    X.loc[years == 2025, "MiscTechHaveWorkedWith_NumPy"] = np.nan    # 2025 did not ask libraries
    X["EdLevel_Bachelor’s degree (B.A., B.S., B.Eng., etc.)"] = (rng.random(n) < 0.5).astype(float)
    X["EdLevel_Unknown"] = 1.0 - X.iloc[:, -1]
    X["YearsCode"] = rng.integers(0, 30, n).astype(float)
    model = HistGradientBoostingClassifier(max_iter=8, random_state=0).fit(X, y)
    return model, X, y, years


def test_export_is_byte_identical_when_run_twice(tmp_path):
    model, X, y, years = synthetic()
    first = export_all(model, list(X.columns), "toy", X, y, years, X.iloc[:300], str(tmp_path / "a"))
    second = export_all(model, list(X.columns), "toy", X, y, years, X.iloc[:300], str(tmp_path / "b"))
    assert [os.path.relpath(p, tmp_path / "a") for p in first] == [os.path.relpath(p, tmp_path / "b") for p in second]
    for a, b in zip(first, second):
        assert open(a, "rb").read() == open(b, "rb").read(), a


def test_export_writes_every_file_and_the_log_prior_is_the_training_share(tmp_path):
    model, X, y, years = synthetic()
    sizes = export_all(model, list(X.columns), "toy", X, y, years, X.iloc[:300], str(tmp_path))
    names = sorted(os.path.basename(p) for p in sizes)
    assert names == ["encoder_golden.json", "engine_golden.json", "family_facts.json", "model.pfm",
                     "skill_links.json"]
    m = read_pfm(open(tmp_path / "src" / "main" / "assets" / "model.pfm", "rb").read())
    share = pd.Series(y).value_counts(normalize=True)
    assert m["log_prior"] == pytest.approx([np.log(share[c]) for c in model.classes_], abs=1e-15)


def test_engine_golden_rows_match_predict_proba_and_keep_missing_as_null(tmp_path):
    model, X, y, years = synthetic()
    export_all(model, list(X.columns), "toy", X, y, years, X.iloc[:300], str(tmp_path))
    golden = json.load(open(tmp_path / "src" / "test" / "resources" / "engine_golden.json", encoding="utf-8"))
    rows = golden["rows"]
    assert [r["kind"] for r in rows].count("test") == 250 and [r["kind"] for r in rows].count("app") == 250
    assert any(v is None for r in rows if r["kind"] == "test" for v in r["x"])
    assert not any(v is None for r in rows if r["kind"] == "app" for v in r["x"])
    A = np.array([[np.nan if v is None else v for v in r["x"]] for r in rows], dtype=np.float64)
    assert np.array_equal(model.predict_proba(pd.DataFrame(A, columns=golden["columns"])),
                          np.array([r["p"] for r in rows]))


def test_encoder_golden_holds_the_special_profiles(tmp_path):
    model, X, y, years = synthetic()
    export_all(model, list(X.columns), "toy", X, y, years, X.iloc[:300], str(tmp_path))
    golden = json.load(open(tmp_path / "src" / "test" / "resources" / "encoder_golden.json", encoding="utf-8"))
    profiles = golden["profiles"]
    assert len(profiles) == 200
    assert golden["options_under_two_questions"] == ["Supabase"]
    assert {p["years_code"] for p in profiles} >= {0, 50, 60}
    assert [p["years"] for p in profiles if p["years_code"] == 60] == [50]
    assert any(p["ignored"] == ["Not a real skill", "Bash/Shell"] for p in profiles)
    unknown = golden["columns"].index("EdLevel_Unknown")
    assert any("EdLevel" not in p["answers"] and unknown in p["ones"] for p in profiles)
    supabase = [i for i, c in enumerate(golden["columns"]) if c.endswith("_Supabase")]
    assert any(set(supabase) <= set(p["ones"]) for p in profiles)
    for p in profiles:                                    # the stored row is exactly what the encoder gives
        row = encode_profile(p["answers"], p["years_code"], golden["columns"])[0].to_numpy()[0]
        ones = [i for i in np.flatnonzero(row == 1) if golden["columns"][i] != "YearsCode"]
        assert ones == p["ones"] and row[golden["columns"].index("YearsCode")] == p["years"]


def test_family_facts_use_asked_training_rows_only():
    model, X, y, years = synthetic()
    facts = family_facts(X, y, years, "toy", [str(c) for c in model.classes_])
    assert facts["survey_years"] == [2025, 2024]
    data_ai = facts["families"]["Data/AI"]
    assert data_ai["train_n"] == int((y == "Data/AI").sum())
    asked = (y == "Data/AI") & (years == 2024)
    numpy = X.loc[asked, "MiscTechHaveWorkedWith_NumPy"].mean()
    assert data_ai["options"]["MiscTechHaveWorkedWith_NumPy"]["share"] == pytest.approx(numpy)
    assert data_ai["options"]["LanguageHaveWorkedWith_Python"]["lift"] > 0
    assert "YearsCode" not in data_ai["options"] and not any(c.startswith("EdLevel") for c in data_ai["options"])


def test_family_facts_give_each_option_its_asked_rows_and_years():
    model, X, y, years = synthetic()
    facts = family_facts(X, y, years, "toy", [str(c) for c in model.classes_])
    data_ai = facts["families"]["Data/AI"]["options"]
    numpy = data_ai["MiscTechHaveWorkedWith_NumPy"]
    assert numpy["n"] == int(((y == "Data/AI") & (years == 2024)).sum()) and numpy["years"] == [2024]
    python = data_ai["LanguageHaveWorkedWith_Python"]
    assert python["n"] == int((y == "Data/AI").sum()) and python["years"] == [2025, 2024]
    assert set(numpy) == {"share", "lift", "n", "years"}


def test_skill_links_keep_strong_frequent_pairs_most_shared_rows_first():
    model, X, y, years = synthetic()
    links = skill_links(X, "toy")["links"]
    rust = links["LanguageHaveWorkedWith_Rust"]
    assert rust[0]["column"] == "WebframeHaveWorkedWith_Rocket" and rust[0]["lift"] > 4
    for column, found in links.items():
        assert len(found) <= 12
        assert all(link["lift"] >= 1.5 and link["rows"] >= 200 for link in found)
        assert [link["rows"] for link in found] == sorted((link["rows"] for link in found), reverse=True)
        assert column not in [link["column"] for link in found]
    # the same option under a second question is not a link
    assert "PlatformHaveWorkedWith_Supabase" not in [l["column"] for l in links["DatabaseHaveWorkedWith_Supabase"]]


def test_a_common_strong_link_outranks_a_rare_high_lift_one():
    # 4,000 rows. SQL in 2,000; Python in 2,400, 1,900 of them with SQL (lift 1.58); COBOL in 220, all with SQL (lift 2.0).
    n = 4000
    sql = np.zeros(n); sql[:2000] = 1
    python = np.zeros(n); python[100:2000] = 1; python[2000:2500] = 1
    cobol = np.zeros(n); cobol[:220] = 1
    X = pd.DataFrame({"LanguageHaveWorkedWith_SQL": sql, "LanguageHaveWorkedWith_Python": python,
                      "LanguageHaveWorkedWith_COBOL": cobol, "YearsCode": np.ones(n)})
    found = skill_links(X, "toy")["links"]["LanguageHaveWorkedWith_SQL"]
    assert [link["column"] for link in found] == ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_COBOL"]
    assert found[0]["lift"] < found[1]["lift"] and found[0]["rows"] == 1900 and found[1]["rows"] == 220


# --- the adjustment a bundle carries (prior and temperature) ------------------------------------------------------

def adjusted_bundle(temperature=1.3, tau=0.3):
    model, X, y, years = synthetic()
    classes = [str(c) for c in model.classes_]
    share = pd.Series(y).value_counts(normalize=True)
    bundle = {"model": model, "columns": list(X.columns), "meta": {"model_version": "toy"},
              "prior_adjust": {"tau": tau, "classes": classes, "log_prior": [float(np.log(share[c])) for c in classes]}}
    if temperature is not None:
        bundle["calibration"] = {"kind": "temperature", "temperature": temperature}
    return bundle, X


@pytest.mark.parametrize("change, message", [
    (lambda b: b.update(role_family={"a": "Web Developer"}), "roles"),
    (lambda b: b.update(calibration={"kind": "isotonic"}), "temperature"),
    (lambda b: b.update(calibration={"kind": "temperature", "temperature": 0.0}), "temperature"),
    (lambda b: b.update(calibration={"kind": "temperature", "temperature": float("nan")}), "temperature"),
    (lambda b: b.update(calibration={"kind": "temperature", "temperature": 1.2, "class_bias": [0.1, 0, 0]}),
     "class_bias"),
    (lambda b: b["prior_adjust"].update(classes=b["prior_adjust"]["classes"][::-1]), "class order"),
    (lambda b: b["prior_adjust"].update(log_prior=[0.0, 0.0]), "one value per class"),
    (lambda b: b["prior_adjust"].update(tau=float("inf")), "tau"),
    (lambda b: b.update(platt={"a": 1.0}), "platt"),
])
def test_an_adjustment_pfm1_cannot_express_is_refused(change, message):
    bundle, _ = adjusted_bundle()
    change(bundle)
    with pytest.raises(ValueError, match=message):
        export_model.bundle_adjustment(bundle)


def test_a_prior_adjusted_and_tempered_bundle_round_trips_exactly():
    import evaluate
    bundle, X = adjusted_bundle()
    adj = export_model.bundle_adjustment(bundle)
    assert adj["temperature"] == 1.3 and adj["tau"] == 0.3 / 1.3
    m = read_pfm(write_pfm(bundle["model"], bundle["columns"], "toy", adj["log_prior"], adj["temperature"],
                           adj["tau"]))
    expected = evaluate.scorer(bundle).predict_proba(X)
    assert np.abs(pfm_predict_proba(m, X.to_numpy(dtype=np.float64)) - expected).max() == 0.0


def test_a_prior_adjusted_bundle_without_a_temperature_keeps_its_ranking():
    import evaluate
    bundle, X = adjusted_bundle(temperature=None)
    adj = export_model.bundle_adjustment(bundle)
    assert adj["temperature"] == 1.0 and adj["tau"] == 0.3
    m = read_pfm(write_pfm(bundle["model"], bundle["columns"], "toy", adj["log_prior"], 1.0, adj["tau"]))
    p = pfm_predict_proba(m, X.to_numpy(dtype=np.float64))
    assert np.abs(p - evaluate.scorer(bundle).predict_proba(X)).max() < 1e-15


def test_a_plain_bundle_exports_with_no_adjustment():
    model, X, y, years = synthetic()
    adj = export_model.bundle_adjustment({"model": model, "columns": list(X.columns), "meta": {}})
    assert adj == {"temperature": 1.0, "tau": 0.0, "log_prior": None}


def test_a_model_file_over_one_mebibyte_is_refused():
    export_model.check_size(b"x" * export_model.MAX_PFM_BYTES)
    with pytest.raises(ValueError, match="1 MiB"):
        export_model.check_size(b"x" * (export_model.MAX_PFM_BYTES + 1))


def wants_synthetic(n=1500, seed=2):
    model, X, y, years = synthetic(n, seed)
    rng = np.random.default_rng(seed)
    X = X.copy()
    X.insert(7, "LanguageWantToWorkWith_Python", (rng.random(n) < 0.4).astype(float))
    X.insert(8, "LanguageWantToWorkWith_Rust", (rng.random(n) < 0.2).astype(float))
    model = HistGradientBoostingClassifier(max_iter=8, random_state=0).fit(X, y)
    return model, X, y, years


def test_a_wants_model_exports_under_its_own_names_with_wants_in_its_golden_files(tmp_path):
    model, X, y, years = wants_synthetic()
    sizes = export_all(model, list(X.columns), "toy-wants", X, y, years, X.iloc[:1000], str(tmp_path),
                       assets=os.path.join("src", "play", "assets"), suffix="_wants", companions=False)
    names = sorted(os.path.relpath(p, tmp_path).replace(os.sep, "/") for p in sizes)
    assert names == ["src/play/assets/model_wants.pfm", "src/test/resources/encoder_golden_wants.json",
                     "src/test/resources/engine_golden_wants.json"]
    golden = json.load(open(tmp_path / "src" / "test" / "resources" / "engine_golden_wants.json", encoding="utf-8"))
    app = [r for r in golden["rows"] if r["kind"] == "app"]
    want_at = [i for i, c in enumerate(golden["columns"]) if "WantToWorkWith" in c]
    assert all(any(r["x"][i] == 1 for i in want_at) for r in app)      # the wants model scores only with a want pick
    enc = json.load(open(tmp_path / "src" / "test" / "resources" / "encoder_golden_wants.json", encoding="utf-8"))
    assert all("wants" in p for p in enc["profiles"])
    for p in enc["profiles"]:
        row, ignored = encode_profile(p["answers"], p["years_code"], enc["columns"], wants=p["wants"])
        x = row.to_numpy(dtype=np.float64)[0]
        years_at = enc["columns"].index("YearsCode")
        assert [int(i) for i in np.flatnonzero(x == 1) if i != years_at] == p["ones"] and ignored == p["ignored"]
