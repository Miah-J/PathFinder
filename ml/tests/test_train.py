"""Tests for the pure helpers and the end-to-end flow of train.py.

The end-to-end test trains on three tiny synthetic survey files, so it needs none of the real (gitignored) CSVs.
Run from ml/:  .venv/Scripts/python -m pytest tests/test_train.py -v
"""
import json
import os
import sys

import joblib  # a pickle format: these tests only load bundles they trained themselves
import numpy as np
import pandas as pd
import pytest
from sklearn.model_selection import train_test_split

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from features import EDU_COL, FAMILIES, QUESTION_COLS, YEARS_COL, build_all_questions_matrix, load_survey
from train import (SEED, build_parser, candidate_models, compare_models, count_options, extra_csv_years, load_dataset,
                   row_weights, run, skill_share_and_lift, split_by_year, sqrt_weights, training_years_median,
                   year_from_path)


def test_year_from_path_reads_the_year_in_the_file_name():
    assert year_from_path("survey_2024.csv") == 2024
    assert year_from_path(os.path.join("some", "folder", "survey_2023.csv")) == 2023
    with pytest.raises(ValueError, match="survey_results_public.csv"):
        year_from_path("survey_results_public.csv")


def test_extra_csv_years_rejects_a_repeated_year_and_the_primary_year():
    assert extra_csv_years(["survey_2024.csv", "survey_2023.csv"]) == {2024: "survey_2024.csv",
                                                                       2023: "survey_2023.csv"}
    with pytest.raises(ValueError, match="2024"):
        extra_csv_years(["survey_2024.csv", "copy_of_survey_2024.csv"])
    with pytest.raises(ValueError, match="2025"):
        extra_csv_years(["survey_2025.csv"])  # 2025 comes from --csv


def test_split_holds_out_2025_and_2024_and_trains_on_all_of_2023():
    years = np.array([2025] * 50 + [2024] * 50 + [2023] * 20)
    families = np.array(["W", "D", "O", "S", "M"] * 10 + ["W", "D", "O", "S", "M"] * 10 + ["W"] * 20)
    train, test = split_by_year(years, families)

    assert set(test) == {2025, 2024}                              # 2023 has no test set
    assert len(test[2025]) == 10 and len(test[2024]) == 10        # 20% of each
    assert train[2023].tolist() == np.flatnonzero(years == 2023).tolist()
    everyone = np.concatenate([*train.values(), *test.values()])
    assert sorted(everyone.tolist()) == list(range(len(years)))   # disjoint and complete

    # The 2025 hold-out is a plain stratified 80/20 split of the 2025 rows, seed 42. That is what keeps the test rows
    # equal to the ones the 2025-only model was scored on.
    rows = np.flatnonzero(years == 2025)
    _, expected = train_test_split(np.arange(len(rows)), test_size=0.2, stratify=families[rows], random_state=SEED)
    assert test[2025].tolist() == rows[expected].tolist()


def test_row_weights_are_sqrt_class_weights_times_the_older_year_weight():
    y = np.array(["W"] * 6 + ["G"] * 2)
    years = np.array([2025, 2025, 2025, 2024, 2024, 2023, 2025, 2023])
    np.testing.assert_allclose(row_weights(y, years, 1.0), sqrt_weights(y))
    np.testing.assert_allclose(row_weights(y, years, 0.5), sqrt_weights(y) * np.where(years == 2025, 1.0, 0.5))


def test_inverse_and_unweighted_class_schemes_for_the_comparison():
    y = np.array(["W"] * 6 + ["G"] * 2)
    years = np.array([2025, 2025, 2025, 2024, 2024, 2023, 2025, 2023])
    older = np.where(years == 2025, 1.0, 0.5)
    inverse = np.where(y == "W", 8 / (2 * 6), 8 / (2 * 2))   # n / (k * class count)
    np.testing.assert_allclose(row_weights(y, years, 0.5, "inverse"), inverse * older)
    np.testing.assert_allclose(row_weights(y, years, 1.0, "none"), np.ones(8))
    np.testing.assert_allclose(row_weights(y, years, 0.5, "none"), older)


def test_training_median_ignores_the_test_rows():
    df = pd.DataFrame({YEARS_COL: ["1", "2", "Less than 1 year", "50", "More than 50 years", None]})
    assert training_years_median(df, np.array([0, 1, 2])) == 1.0          # median of 1, 2, 0
    assert training_years_median(df, np.array([0, 1, 2, 3, 4])) == 2.0   # 51 for "More than 50 years", as in features


def test_lift_ignores_rows_where_the_question_was_not_asked():
    nan = np.nan
    X = pd.DataFrame({
        "LanguageHaveWorkedWith_Python": [1, 0, nan, nan, 1, 1],       # asked on rows 0, 1, 4, 5
        "MiscTechHaveWorkedWith_Pandas": [nan, nan, 1, 0, 0, 0],       # asked on rows 2, 3, 4, 5
        "LanguageHaveWorkedWith_Kotlin": [nan, nan, nan, nan, 1, 0],   # family A never saw it
    })
    y = np.array(["A", "A", "A", "A", "B", "B"])
    share, lift = skill_share_and_lift(X, y)

    # Python: A ticked it on 1 of its 2 asked rows, B on 2 of 2, everyone on 3 of 4 asked rows.
    assert share.loc["A", "LanguageHaveWorkedWith_Python"] == pytest.approx(0.5)
    assert share.loc["B", "LanguageHaveWorkedWith_Python"] == pytest.approx(1.0)
    assert lift.loc["A", "LanguageHaveWorkedWith_Python"] == pytest.approx(0.5 - 0.75)
    assert lift.loc["B", "LanguageHaveWorkedWith_Python"] == pytest.approx(1.0 - 0.75)
    # Pandas: A 1 of 2, B 0 of 2, everyone 1 of 4.
    assert lift.loc["A", "MiscTechHaveWorkedWith_Pandas"] == pytest.approx(0.5 - 0.25)
    assert lift.loc["B", "MiscTechHaveWorkedWith_Pandas"] == pytest.approx(0.0 - 0.25)
    # A family with no asked rows has no evidence: no share, and a lift of 0 rather than a missing value.
    assert np.isnan(share.loc["A", "LanguageHaveWorkedWith_Kotlin"])
    assert lift.loc["A", "LanguageHaveWorkedWith_Kotlin"] == 0.0
    assert lift.notna().all().all()


def test_option_counts_count_ticks_per_question_and_skip_other_columns():
    nan = np.nan
    X = pd.DataFrame({
        "LanguageHaveWorkedWith_Python": [1, 0, nan, 1],
        "LanguageHaveWorkedWith_C#": [0, 0, 0, 1],
        "LanguageHaveWorkedWith_Never": [0, 0, 0, 0],
        "MiscTechHaveWorkedWith_Pandas": [nan, nan, 1, 0],
        f"{EDU_COL}_Other (please specify):": [1, 0, 0, 1],
        YEARS_COL: [3.0, 4.0, 5.0, 6.0],
    })
    assert count_options(X) == {
        "LanguageHaveWorkedWith": {"Python": 2, "C#": 1, "Never": 0},   # an unticked option still appears, with 0
        "MiscTechHaveWorkedWith": {"Pandas": 1},
    }


def test_parser_defaults_and_choices():
    parser = build_parser()
    args = parser.parse_args(["--csv", "a.csv", "--version", "v1"])
    assert (args.questions, args.older_weight, args.extra_csv) == ("all", 1.0, [])
    assert args.out == os.path.join("models", "pathfinder_model.joblib")

    args = parser.parse_args(["--csv", "a.csv", "--extra-csv", "survey_2024.csv", "survey_2023.csv",
                              "--questions", "2025", "--older-weight", "0.5", "--version", "v1"])
    assert (args.questions, args.older_weight, args.extra_csv) == ("2025", 0.5, ["survey_2024.csv", "survey_2023.csv"])

    with pytest.raises(SystemExit):
        parser.parse_args(["--csv", "a.csv", "--version", "v1", "--questions", "everything"])
    with pytest.raises(SystemExit):
        parser.parse_args(["--csv", "a.csv"])   # a model is never shipped without a version


# --- end to end ---------------------------------------------------------------------------------------------------

PROFILES = {   # family -> (DevType, languages, platform answers, web frameworks, libraries asked in 2023-24 only)
    "Web Developer": ("Developer, back-end", "JavaScript;TypeScript", "Vercel", "React", "jQuery"),
    "Data/AI": ("Data scientist or machine learning specialist", "Python;R", "Databricks", "", "Pandas;NumPy"),
    "DevOps/Cloud": ("DevOps specialist", "Bash/Shell (all shells)", "Docker;Kubernetes", "", "Ansible"),
    "Systems/Embedded": ("Developer, embedded applications or devices", "C;C++", "Arduino", "", "Qt"),
    "Mobile Developer": ("Developer, mobile", "Kotlin;Swift", "Firebase", "", "Flutter"),
    "Game/Graphics": ("Developer, game or graphics", "C#", "Unity 3D", "", "Unity"),
}


def write_synthetic_survey(path, year, per_family):
    rows = []
    for i in range(per_family):
        for family, (devtype, langs, platform, web, misc) in PROFILES.items():
            row = {"ResponseId": len(rows) + 1, "DevType": devtype,
                   EDU_COL: ["Bachelor’s degree (B.A., B.S., B.Eng., etc.)", "Something else"][i % 2],
                   YEARS_COL: [1, 3, 5, 8, 12, 20][i % 6], "Country": "Kenya" if i == 0 else "Elsewhere",
                   "LanguageHaveWorkedWith": langs + (";Python" if i % 3 == 0 else ""),
                   "DatabaseHaveWorkedWith": "PostgreSQL" if i % 2 else "SQLite",
                   "PlatformHaveWorkedWith": platform, "WebframeHaveWorkedWith": web}
            if year < 2025:   # the older surveys also asked about libraries, and about tools separately from platforms
                row["MiscTechHaveWorkedWith"] = misc
                row["ToolsTechHaveWorkedWith"] = "npm" if family == "Web Developer" else ""
            rows.append(row)
    pd.DataFrame(rows).to_csv(path, index=False)


@pytest.fixture(scope="module")
def trained(tmp_path_factory):
    folder = tmp_path_factory.mktemp("synthetic")
    write_synthetic_survey(folder / "survey_results_public.csv", 2025, per_family=12)
    write_synthetic_survey(folder / "survey_2024.csv", 2024, per_family=12)
    write_synthetic_survey(folder / "survey_2023.csv", 2023, per_family=6)
    out = folder / "models" / "pathfinder_model.joblib"
    run(csv=str(folder / "survey_results_public.csv"),
        extra_csv=[str(folder / "survey_2024.csv"), str(folder / "survey_2023.csv")],
        questions="all", older_weight=1.0, version="test-version", out=str(out),
        metrics_path=str(folder / "metrics.json"), min_positives=1)
    return joblib.load(out), folder


def test_bundle_has_the_agreed_keys(trained):
    bundle, _ = trained
    assert {"model", "columns", "classes", "years_median", "lift", "family_share", "asked",
            "option_counts", "meta"} <= set(bundle)
    assert bundle["classes"] == sorted(FAMILIES)
    assert set(bundle["asked"]) == {2025, 2024, 2023}
    assert set(bundle["asked"][2024]) == set(QUESTION_COLS)
    assert bundle["asked"][2025]["MiscTechHaveWorkedWith"] == set()
    assert list(bundle["lift"].index) == bundle["classes"]
    assert bundle["lift"].notna().all().all()
    assert "MiscTechHaveWorkedWith" in bundle["option_counts"]


def test_meta_records_version_rows_hashes_and_both_test_sets(trained):
    bundle, folder = trained
    meta = bundle["meta"]
    assert meta["model_version"] == "test-version"
    # 72 usable rows in each of 2025 and 2024 (scikit-learn rounds the test share up: 15 test, 57 train) and 36 in 2023,
    # all of which train.
    assert meta["train_rows"] == 57 + 57 + 36
    assert set(meta["csv_sha256"]) == {"survey_results_public.csv", "survey_2024.csv", "survey_2023.csv"}
    assert all(len(h) == 64 for h in meta["csv_sha256"].values())
    assert meta["data_files"] == {2025: "survey_results_public.csv", 2024: "survey_2024.csv", 2023: "survey_2023.csv"}
    assert (meta["questions"], meta["older_weight"]) == ("all", 1.0)
    for year, n_test in ((2025, 15), (2024, 15)):
        m = meta["metrics"][year]
        assert m["n"] == n_test
        assert {"accuracy", "macro_f1", "top3", "top5", "baseline", "majority"} <= set(m)
    assert meta["metrics"][2025]["majority"] in FAMILIES


def test_the_saved_model_scores_requests_encoded_with_the_saved_columns(trained):
    bundle, folder = trained
    df, asked = load_survey(str(folder / "survey_2024.csv"), 2024)
    X = build_all_questions_matrix(df.head(5), bundle["asked"], columns=bundle["columns"],
                                   years_median=bundle["years_median"])
    proba = bundle["model"].predict_proba(X)
    assert proba.shape == (5, 6)
    np.testing.assert_allclose(proba.sum(axis=1), 1.0)
    assert list(bundle["model"].classes_) == bundle["classes"]


def test_2025_questions_mode_drops_options_2025_did_not_ask(tmp_path):
    write_synthetic_survey(tmp_path / "survey_results_public.csv", 2025, per_family=12)
    write_synthetic_survey(tmp_path / "survey_2024.csv", 2024, per_family=12)
    out = tmp_path / "m.joblib"
    run(csv=str(tmp_path / "survey_results_public.csv"), extra_csv=[str(tmp_path / "survey_2024.csv")],
        questions="2025", older_weight=0.5, version="v", out=str(out), metrics_path=str(tmp_path / "metrics.json"),
        min_positives=1)
    bundle = joblib.load(out)
    assert not [c for c in bundle["columns"] if c.startswith("MiscTechHaveWorkedWith_")]
    assert bundle["meta"]["questions"] == "2025"
    assert bundle["meta"]["older_weight"] == 0.5


# --- --compare ----------------------------------------------------------------------------------------------------

COMPARED = ["Logistic Regression", "Random Forest (300 trees)", "HGB, no weights", "HGB, inverse-frequency weights",
            "HGB, sqrt-dampened weights (shipped)"]


def test_compare_returns_one_row_per_model_with_the_expected_keys(trained):
    bundle, folder = trained
    data = load_dataset(str(folder / "survey_results_public.csv"),
                        [str(folder / "survey_2024.csv"), str(folder / "survey_2023.csv")],
                        "all", min_positives=1, verbose=False)
    assert [name for name, _, _ in candidate_models()] == COMPARED
    rows, baselines = compare_models(data, 1.0, shipped=bundle["model"])

    assert [r["model"] for r in rows] == COMPARED
    for r in rows:
        assert set(r["test_sets"]) == {2025, 2024}
        for metrics in r["test_sets"].values():
            assert set(metrics) == {"accuracy", "macro_f1", "top3", "top5"}
            assert all(0.0 <= v <= 1.0 for v in metrics.values())
    # Only Logistic Regression reports whether it converged; the others have nothing to report.
    assert [r["model"] for r in rows if "converged" in r] == ["Logistic Regression"]
    assert rows[0]["iterations"] >= 1
    assert set(baselines) == {2025, 2024}
    # The shipped row is the shipped model scored again: same numbers as the train report.
    for year in (2025, 2024):
        assert rows[-1]["test_sets"][year]["accuracy"] == bundle["meta"]["metrics"][year]["accuracy"]
        assert rows[-1]["test_sets"][year]["macro_f1"] == bundle["meta"]["metrics"][year]["macro_f1"]


def test_compare_flag_prints_the_table_and_records_it_in_metrics_json(tmp_path, capsys):
    write_synthetic_survey(tmp_path / "survey_results_public.csv", 2025, per_family=12)
    write_synthetic_survey(tmp_path / "survey_2024.csv", 2024, per_family=12)
    paths = dict(csv=str(tmp_path / "survey_results_public.csv"), extra_csv=[str(tmp_path / "survey_2024.csv")],
                 questions="all", older_weight=0.5, version="v", out=str(tmp_path / "m.joblib"),
                 metrics_path=str(tmp_path / "metrics.json"), min_positives=1)

    run(**paths)
    assert "Model comparison" not in capsys.readouterr().out          # without --compare nothing changes
    assert "model_comparison" not in json.loads((tmp_path / "metrics.json").read_text())

    run(**paths, compare=True)
    out = capsys.readouterr().out
    assert "Model comparison" in out and all(name in out for name in COMPARED)
    recorded = json.loads((tmp_path / "metrics.json").read_text())["model_comparison"]
    assert [r["model"] for r in recorded] == COMPARED
    assert set(recorded[0]["test_sets"]) == {"2025", "2024"}           # JSON turns the year keys into strings


def test_parser_has_an_optional_compare_flag():
    parser = build_parser()
    assert parser.parse_args(["--csv", "a.csv", "--version", "v1"]).compare is False
    assert parser.parse_args(["--csv", "a.csv", "--version", "v1", "--compare"]).compare is True


# --- unweighted training with a prior adjustment -------------------------------------------------------------------

def test_parser_weights_default_to_sqrt_and_adjust_prior_is_off():
    args = build_parser().parse_args(["--csv", "a.csv", "--version", "v1"])
    assert (args.weights, args.adjust_prior) == ("sqrt", False)
    args = build_parser().parse_args(["--csv", "a.csv", "--version", "v1", "--weights", "none", "--adjust-prior"])
    assert (args.weights, args.adjust_prior) == ("none", True)
    with pytest.raises(SystemExit):
        build_parser().parse_args(["--csv", "a.csv", "--version", "v1", "--weights", "inverse"])


def test_fit_model_without_weights_equals_a_plain_fit():
    from sklearn.ensemble import HistGradientBoostingClassifier
    from train import fit_model
    rng = np.random.default_rng(0)
    X = pd.DataFrame(rng.random((120, 4)), columns=list("abcd"))
    y = np.array(["x"] * 90 + ["y"] * 30)
    years = np.array([2025] * 60 + [2024] * 60)
    plain = HistGradientBoostingClassifier(random_state=SEED).fit(X, y)
    np.testing.assert_allclose(fit_model(X, y, years, 1.0, "none").predict_proba(X), plain.predict_proba(X))
    assert not np.allclose(fit_model(X, y, years, 1.0).predict_proba(X), plain.predict_proba(X))   # sqrt differs


def survey_folder(tmp_path):
    write_synthetic_survey(tmp_path / "survey_results_public.csv", 2025, per_family=12)
    write_synthetic_survey(tmp_path / "survey_2024.csv", 2024, per_family=12)
    write_synthetic_survey(tmp_path / "survey_2023.csv", 2023, per_family=6)
    return dict(csv=str(tmp_path / "survey_results_public.csv"),
                extra_csv=[str(tmp_path / "survey_2024.csv"), str(tmp_path / "survey_2023.csv")],
                questions="all", older_weight=1.0, metrics_path=str(tmp_path / "metrics.json"), min_positives=1)


def test_adjust_prior_stores_tau_and_the_training_prior_and_skips_the_test_sets(tmp_path, capsys):
    from adjust import TAU_GRID, adjust
    out = tmp_path / "models" / "candidates" / "c.joblib"
    run(**survey_folder(tmp_path), version="cand", out=str(out), weights="none", adjust_prior=True)
    bundle = joblib.load(out)   # trained just above
    pa = bundle["prior_adjust"]
    assert pa["tau"] in [float(t) for t in TAU_GRID]
    assert pa["classes"] == bundle["classes"] == sorted(FAMILIES)
    assert np.isclose(np.exp(pa["log_prior"]).sum(), 1.0)
    assert len(pa["out_of_fold"]) == len(TAU_GRID)
    assert bundle["meta"]["weights"] == "none"
    assert bundle["meta"]["metrics"] == {}          # no test set was scored
    printed = capsys.readouterr().out
    assert "test set" not in printed and "Prior adjustment" in printed
    row = pd.DataFrame(np.zeros((1, len(bundle["columns"]))), columns=bundle["columns"])
    p = adjust(bundle["model"].predict_proba(row), pa["log_prior"], pa["tau"])
    assert np.isclose(p.sum(), 1.0)


def test_a_candidate_cannot_overwrite_the_shipped_model_and_flags_must_agree(tmp_path):
    kwargs = survey_folder(tmp_path)
    with pytest.raises(ValueError, match="shipped model"):
        run(**kwargs, version="c", out=os.path.join("models", "pathfinder_model.joblib"), weights="none")
    with pytest.raises(ValueError, match="weights none"):
        run(**kwargs, version="c", out=str(tmp_path / "c.joblib"), adjust_prior=True)
    with pytest.raises(ValueError, match="gate"):
        run(**kwargs, version="c", out=str(tmp_path / "c.joblib"), weights="none", adjust_prior=True, compare=True)


# --- training with 2026 (20% held out) ----------------------------------------------------------------------------

from features import ASKED_PREFIX, SECTION_CHOOSER_COL, YEAR_SECTIONS   # noqa: E402

ROLES_2026 = {"Web Developer": "Developer, back-end", "Data/AI": "Data scientist", "DevOps/Cloud": "DevOps engineer or professional",
              "Systems/Embedded": "Developer, embedded applications or devices", "Mobile Developer": "Developer, mobile",
              "Game/Graphics": "Developer, game or graphics"}


def write_synthetic_2026(path, per_family):
    """2026-shaped rows: renamed columns, a section chooser, and a third of the rows asked no technology question."""
    sections = YEAR_SECTIONS[2026]
    rows = []
    for i in range(per_family):
        for family, (_, langs, platform, web, _) in PROFILES.items():
            asked = [] if i % 3 == 0 else (["LanguageHaveWorkedWith", "PlatformHaveWorkedWith"] if i % 3 == 1
                                           else ["LanguageHaveWorkedWith"])
            rows.append({"ResponseId": len(rows) + 1, "Role": ROLES_2026[family],
                         "Education": "Bachelor's degree (B.A., B.S., B.Eng., etc.)", "YearsCode": [1, 4, 9][i % 3],
                         "Country": "Kenya", SECTION_CHOOSER_COL: ";".join(sections[q] for q in asked) or None,
                         "LanguagesHaveWorkedWith": langs if asked else None,
                         "DatabasesHaveWorkedWith": None,
                         "CloudPlatHaveWorkedWith": platform if "PlatformHaveWorkedWith" in asked else None,
                         "WebFrameworkHaveWorkedWith": None})
    pd.DataFrame(rows).to_csv(path, index=False)


@pytest.fixture(scope="module")
def with_2026(tmp_path_factory):
    folder = tmp_path_factory.mktemp("with2026")
    write_synthetic_survey(folder / "survey_results_public.csv", 2025, per_family=12)
    write_synthetic_survey(folder / "survey_2024.csv", 2024, per_family=12)
    write_synthetic_survey(folder / "survey_2023.csv", 2023, per_family=6)
    write_synthetic_2026(folder / "survey_2026.csv", per_family=15)
    args = (str(folder / "survey_results_public.csv"), [str(folder / "survey_2024.csv"), str(folder / "survey_2023.csv")])
    without = load_dataset(*args, min_positives=1, verbose=False)
    both = load_dataset(*args, min_positives=1, verbose=False, csv_2026=str(folder / "survey_2026.csv"))
    return without, both, folder


def test_2026_leaves_the_earlier_years_exactly_as_they_were(with_2026):
    without, both, _ = with_2026
    n0 = len(without.X)
    pd.testing.assert_frame_equal(both.X.iloc[:n0], without.X)
    assert list(both.X.columns) == list(without.X.columns)
    assert both.years_median == without.years_median
    for yr in without.train_idx:
        np.testing.assert_array_equal(both.train_idx[yr], without.train_idx[yr])
    for yr in without.test_idx:
        np.testing.assert_array_equal(both.test_idx[yr], without.test_idx[yr])


def test_2026_rows_are_split_80_20_on_family_and_appended(with_2026):
    without, both, _ = with_2026
    n0, n26 = len(without.X), len(both.X) - len(without.X)
    tr, te = both.train_idx[2026], both.test_idx[2026]
    assert n26 == 90 and len(te) == 18 and len(tr) == 72
    assert sorted(np.concatenate([tr, te]).tolist()) == list(range(n0, n0 + n26))
    assert (np.diff(tr) > 0).all() and (np.diff(te) > 0).all()     # file order
    assert set(pd.Series(both.y[te]).value_counts()) == {3}         # stratified: 3 test rows per family
    assert (both.year[n0:] == 2026).all()


def test_2026_asked_flags_line_up_with_each_rows_own_cells(with_2026):
    # What the M10 bug got wrong: a row's "asked at least one question" flag must describe that same row's cells.
    _, both, _ = with_2026
    skill_cols = [c for c in both.X.columns if c.split("_")[0] in YEAR_SECTIONS[2026]]
    any_cell = both.X[skill_cols].notna().any(axis=1).to_numpy()
    rows_2026 = np.flatnonzero(both.year == 2026)
    np.testing.assert_array_equal(both.asked_any[rows_2026], any_cell[rows_2026])
    assert both.asked_any[both.year != 2026].all()
    assert 0 < both.asked_any[rows_2026].sum() < len(rows_2026)


def test_scored_sets_name_the_2026_held_out_rows_and_the_asked_subset(with_2026):
    import evaluate
    _, both, _ = with_2026
    sets = evaluate.scored_sets(both)
    assert list(sets) == ["2025", "2024", "2026", "2026_asked"]
    rows, _ = sets["2026_asked"]
    np.testing.assert_array_equal(rows, both.test_idx[2026][both.asked_any[both.test_idx[2026]]])


def test_a_2026_trained_bundle_reloads_through_evaluate(with_2026, tmp_path):
    import evaluate
    without, both, folder = with_2026
    kwargs = dict(csv=str(folder / "survey_results_public.csv"),
                  extra_csv=[str(folder / "survey_2024.csv"), str(folder / "survey_2023.csv")], questions="all",
                  older_weight=1.0, metrics_path=str(tmp_path / "m.json"), min_positives=1)
    out = tmp_path / "c.joblib"
    run(**kwargs, version="c26", out=str(out), weights="none", csv_2026=str(folder / "survey_2026.csv"))
    bundle = joblib.load(out)   # trained just above
    assert bundle["meta"]["data_files"][2026] == "survey_2026.csv"
    assert bundle["meta"]["test_rows_by_year"][2026] == 18
    with pytest.raises(SystemExit, match="csv-2026"):
        evaluate.bundle_dataset(bundle, str(folder))
    data = evaluate.bundle_dataset(bundle, str(folder), str(folder / "survey_2026.csv"))
    assert evaluate.same_rows(data, both)
    with pytest.raises(ValueError, match="never trains on 2026"):
        run(**kwargs, version="c", out=os.path.join("models", "pathfinder_model.joblib"),
            csv_2026=str(folder / "survey_2026.csv"))


# --- counts and wants through load_dataset ------------------------------------------------------------------------

def test_counts_append_n_columns_and_leave_every_other_column_alone(with_2026):
    from features import COUNT_ALL, COUNT_COLS, COUNT_PREFIX
    _, both, folder = with_2026
    args = (str(folder / "survey_results_public.csv"), [str(folder / "survey_2024.csv"), str(folder / "survey_2023.csv")])
    counted = load_dataset(*args, min_positives=1, verbose=False, csv_2026=str(folder / "survey_2026.csv"), counts=True)
    assert list(counted.X.columns) == list(both.X.columns) + COUNT_COLS
    pd.testing.assert_frame_equal(counted.X[list(both.X.columns)], both.X)
    assert evaluate_same_rows(counted, both)
    rows_2026 = np.flatnonzero(both.year == 2026)
    lang = counted.X[COUNT_PREFIX + "LanguageHaveWorkedWith"].to_numpy()
    asked_lang = both.X[[c for c in both.X.columns if c.startswith("LanguageHaveWorkedWith_")]].notna().any(axis=1)
    np.testing.assert_array_equal(np.isnan(lang), ~asked_lang.to_numpy())   # missing exactly where not asked
    np.testing.assert_array_equal(np.isnan(counted.X[COUNT_ALL].to_numpy()[rows_2026]), ~both.asked_any[rows_2026])


def test_wants_add_want_columns_and_leave_the_have_columns_alone(tmp_path):
    from features import WANT_COLS
    def write(path, year, n):
        rows = []
        for i in range(n):
            for family, (devtype, langs, platform, web, misc) in PROFILES.items():
                rows.append({"ResponseId": len(rows) + 1, "DevType": devtype, EDU_COL: "Something else",
                             YEARS_COL: 3, "Country": "Kenya", "LanguageHaveWorkedWith": langs,
                             "PlatformHaveWorkedWith": platform, "WebframeHaveWorkedWith": web,
                             "LanguageWantToWorkWith": "Rust" if i % 2 else "Go",
                             **({"MiscTechHaveWorkedWith": misc, "MiscTechWantToWorkWith": "PyTorch",
                                 "ToolsTechWantToWorkWith": "Docker"} if year < 2025 else {})})
        pd.DataFrame(rows).to_csv(path, index=False)
    for name, year in (("survey_results_public.csv", 2025), ("survey_2024.csv", 2024), ("survey_2023.csv", 2023)):
        write(tmp_path / name, year, 10)
    args = (str(tmp_path / "survey_results_public.csv"), [str(tmp_path / "survey_2024.csv"), str(tmp_path / "survey_2023.csv")])
    plain = load_dataset(*args, min_positives=1, verbose=False)
    wants = load_dataset(*args, min_positives=1, verbose=False, wants=True)
    want_cols = [c for c in wants.X.columns if c.split("_")[0] in WANT_COLS]
    assert {"LanguageWantToWorkWith_Rust", "PlatformWantToWorkWith_Docker", "MiscTechWantToWorkWith_PyTorch"} <= set(want_cols)
    pd.testing.assert_frame_equal(wants.X[list(plain.X.columns)], plain.X)
    assert wants.X.loc[wants.year == 2025, "MiscTechWantToWorkWith_PyTorch"].isna().all()   # 2025 did not ask
    assert evaluate_same_rows(wants, plain)


def evaluate_same_rows(a, b):
    import evaluate
    return evaluate.same_rows(a, b)



def test_thin_copies_change_the_fit_deterministically():
    from train import fit_model
    rng = np.random.default_rng(0)
    X = pd.DataFrame((rng.random((300, 20)) < 0.5).astype(float), columns=[f"LanguageHaveWorkedWith_L{i}" for i in range(20)])
    y = np.array(["x", "y", "z"])[(X.iloc[:, :3].sum(axis=1).to_numpy() > 1).astype(int) + (X.iloc[:, 5].to_numpy() > 0)]
    years = np.full(300, 2025)
    a = fit_model(X, y, years, 1.0, "none", 1).predict_proba(X)
    b = fit_model(X, y, years, 1.0, "none", 1).predict_proba(X)
    c = fit_model(X, y, years, 1.0, "none").predict_proba(X)
    np.testing.assert_array_equal(a, b)
    assert not np.allclose(a, c)


def test_parser_thin_copies_defaults_to_zero():
    assert build_parser().parse_args(["--csv", "a.csv", "--version", "v"]).thin_copies == 0
    assert build_parser().parse_args(["--csv", "a.csv", "--version", "v", "--thin-copies", "1"]).thin_copies == 1



def test_no_cross_fit_fold_trains_on_a_copy_of_a_row_it_predicts(monkeypatch):
    # Thinned copies are made inside each fold's fit, from that fold's training rows only. Every row carries a unique
    # id in YearsCode (thinning never touches it), so a copy of a held-out row would show up by its id.
    import types
    import evaluate
    import train
    rng = np.random.default_rng(0)
    n = 300
    X = pd.DataFrame((rng.random((n, 10)) < 0.6).astype(float),
                     columns=[f"LanguageHaveWorkedWith_L{i}" for i in range(10)])
    X[YEARS_COL] = np.arange(n, dtype=float)
    y = np.array(["a", "b", "c"])[rng.integers(0, 3, n)]
    data = types.SimpleNamespace(X=X, y=y, year=np.full(n, 2025), questions="all",
                                 train_rows=np.arange(n), train_idx={2025: np.arange(n)}, test_idx={})
    fits, predicts = [], []

    class Recorder:
        def __init__(self, random_state=None):
            pass

        def fit(self, X, y, sample_weight=None):
            fits.append(set(X[YEARS_COL].astype(int)))
            assert len(X) == 2 * len(fits[-1])           # one copy per fold row
            self.classes_ = np.unique(y)
            return self

        def predict_proba(self, X):
            predicts.append(set(X[YEARS_COL].astype(int)))
            return np.full((len(X), len(self.classes_)), 1 / len(self.classes_))

    monkeypatch.setattr(train, "HistGradientBoostingClassifier", Recorder)
    evaluate.cross_fit(lambda Xf, yf, yrs: train.fit_model(Xf, yf, yrs, 1.0, "none", 1), data)
    assert len(fits) == len(predicts) == 5
    for fitted, predicted in zip(fits, predicts):
        assert not fitted & predicted
    assert set().union(*predicts) == set(range(n))


# --- roles as the training target ---------------------------------------------------------------------------------

def test_role_summed_adds_each_familys_roles():
    from train import RoleSummed

    class Fixed:
        classes_ = np.array(["back-end", "data-scientist", "front-end"])

        def predict_proba(self, X):
            return np.array([[0.2, 0.5, 0.3], [0.6, 0.1, 0.3]])

    m = RoleSummed(Fixed(), {"back-end": "Web Developer", "front-end": "Web Developer", "data-scientist": "Data/AI"})
    assert list(m.classes_) == ["Data/AI", "Web Developer"]
    np.testing.assert_allclose(m.predict_proba(None), [[0.5, 0.5], [0.1, 0.9]])
    keys, p = m.role_proba(None)
    assert list(keys) == list(Fixed.classes_) and p.shape == (2, 3)


def test_cross_fit_gives_a_role_recipe_roles_and_a_family_recipe_families(monkeypatch):
    import types
    import evaluate
    import train
    from train import recipe
    rng = np.random.default_rng(0)
    n = 200
    X = pd.DataFrame(rng.random((n, 3)), columns=["a", "b", YEARS_COL])
    roles = np.array(["back-end", "front-end", "data-scientist", "analyst"])[rng.integers(0, 4, n)]
    fam = np.array([{"back-end": "Web Developer", "front-end": "Web Developer"}.get(r, "Data/AI") for r in roles])
    data = types.SimpleNamespace(X=X, y=fam, role=roles, year=np.full(n, 2025), questions="all",
                                 train_rows=np.arange(n), train_idx={2025: np.arange(n)}, test_idx={})
    seen = []

    def spy(X, y, years, older_weight, weights="sqrt", thin_copies=0, hgb=None, skip_wants=0.0):
        seen.append(set(y))
        from sklearn.linear_model import LogisticRegression
        return LogisticRegression(max_iter=200).fit(X, y)

    monkeypatch.setattr(train, "fit_model", spy)
    p_role = evaluate.cross_fit(recipe(1.0, "none", 0, "role"), data)
    assert all(s <= set(roles) for s in seen) and p_role.shape == (n, 2)
    np.testing.assert_allclose(p_role.sum(axis=1), 1.0)
    seen.clear()
    evaluate.cross_fit(recipe(1.0, "none", 0, "family"), data)
    assert all(s <= set(fam) for s in seen)


def test_a_role_bundle_stores_its_roles_and_scores_as_families(tmp_path):
    import evaluate
    write_synthetic_survey(tmp_path / "survey_results_public.csv", 2025, per_family=12)
    write_synthetic_survey(tmp_path / "survey_2024.csv", 2024, per_family=12)
    write_synthetic_survey(tmp_path / "survey_2023.csv", 2023, per_family=6)
    out = tmp_path / "r.joblib"
    run(csv=str(tmp_path / "survey_results_public.csv"),
        extra_csv=[str(tmp_path / "survey_2024.csv"), str(tmp_path / "survey_2023.csv")], questions="all",
        older_weight=1.0, version="roles", out=str(out), metrics_path=str(tmp_path / "m.json"), min_positives=1,
        weights="none", target="role")
    bundle = joblib.load(out)   # trained just above
    assert bundle["meta"]["target"] == "role" and bundle["classes"] == sorted(FAMILIES)
    assert set(bundle["role_family"].values()) <= set(FAMILIES)
    scorer = evaluate.scorer(bundle)
    data = evaluate.bundle_dataset(bundle, str(tmp_path))
    p = scorer.predict_proba(data.X.iloc[:5])
    assert p.shape == (5, len(FAMILIES)) and np.allclose(p.sum(axis=1), 1.0)
    assert evaluate.bundle_recipe(bundle).target == "role"
    with pytest.raises(ValueError, match="shipped model"):
        run(csv=str(tmp_path / "survey_results_public.csv"), extra_csv=[], questions="all", older_weight=1.0,
            version="r", out=os.path.join("models", "pathfinder_model.joblib"), metrics_path=str(tmp_path / "m.json"),
            target="role")


# --- tuned HistGradientBoosting and the skip-aware copies -----------------------------------------------------------

def test_tuned_fit_keeps_validation_rows_and_their_copies_out_of_the_fit(monkeypatch):
    import train
    rng = np.random.default_rng(0)
    n = 400
    X = pd.DataFrame((rng.random((n, 10)) < 0.6).astype(float),
                     columns=[f"LanguageHaveWorkedWith_L{i}" for i in range(10)])
    X[YEARS_COL] = np.arange(n, dtype=float)          # a unique id that thinning never touches
    y = np.array(["a", "b"])[rng.integers(0, 2, n)]
    seen = {}

    class Recorder:
        def __init__(self, **kwargs):
            seen["kwargs"] = kwargs

        def fit(self, X, y, sample_weight=None, X_val=None, y_val=None, sample_weight_val=None):
            seen["fit"], seen["val"] = set(X[YEARS_COL].astype(int)), set(X_val[YEARS_COL].astype(int))
            seen["sizes"] = (len(X), len(X_val))
            return self

    monkeypatch.setattr(train, "HistGradientBoostingClassifier", Recorder)
    train.fit_model(X, y, np.full(n, 2025), 1.0, "none", 1, hgb={"learning_rate": 0.05, "max_iter": 1000})
    assert not seen["fit"] & seen["val"]
    assert len(seen["val"]) == round(n * train.HGB_INNER_VALIDATION)
    assert seen["sizes"] == (2 * len(seen["fit"]), 2 * len(seen["val"]))   # each part has its own copies
    assert seen["kwargs"]["early_stopping"] is True and seen["kwargs"]["max_iter"] == 1000
    assert seen["kwargs"]["n_iter_no_change"] == train.HGB_NO_CHANGE


def test_without_hgb_settings_the_fit_is_unchanged():
    from sklearn.ensemble import HistGradientBoostingClassifier
    from augment import thinned_copies
    from train import fit_model
    rng = np.random.default_rng(1)
    X = pd.DataFrame((rng.random((300, 12)) < 0.5).astype(float),
                     columns=[f"LanguageHaveWorkedWith_L{i}" for i in range(12)])
    y = np.array(["x", "y", "z"])[(X.iloc[:, :3].sum(axis=1) > 1).astype(int) + (X.iloc[:, 5] > 0).astype(int)]
    Xa, ya, wa = thinned_copies(X, y, np.ones(300), 1, np.random.default_rng(SEED))
    plain = HistGradientBoostingClassifier(random_state=SEED).fit(Xa, ya, sample_weight=wa)
    np.testing.assert_array_equal(fit_model(X, y, np.full(300, 2025), 1.0, "none", 1).predict_proba(X),
                                  plain.predict_proba(X))


def test_parser_and_guards_for_hgb_and_skip_wants(tmp_path):
    args = build_parser().parse_args(["--csv", "a.csv", "--version", "v", "--hgb", '{"max_iter": 500}',
                                      "--skip-wants", "0.5"])
    assert json.loads(args.hgb) == {"max_iter": 500} and args.skip_wants == 0.5
    kwargs = dict(csv=str(tmp_path / "none.csv"), extra_csv=[], questions="all", older_weight=1.0, version="v",
                  metrics_path=str(tmp_path / "m.json"))
    with pytest.raises(ValueError, match="shipped model"):
        run(**kwargs, out=os.path.join("models", "pathfinder_model.joblib"), hgb={"max_iter": 500})
    with pytest.raises(ValueError, match="skip-wants"):
        run(**kwargs, out=str(tmp_path / "c.joblib"), skip_wants=0.5)
