"""Tests for evaluate.py on synthetic data only (CI has no survey files).
Run from ml/:  .venv/Scripts/python -m pytest tests/test_evaluate.py -v
"""
import os
import sys
from types import SimpleNamespace

import numpy as np
import pandas as pd
import pytest
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, f1_score, log_loss, top_k_accuracy_score

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import evaluate
from evaluate import (AFRICA, MIN_SLICE_ROWS, THIN_KS, THIN_MODES, cross_fit, expected_calibration_error,
                      in_africa, metrics, paired_bootstrap, thin, thinned_sets)

CLASSES = np.array(["A", "B", "C", "D"])


def toy_predictions(n=400, seed=0):
    rng = np.random.default_rng(seed)
    y = CLASSES[rng.integers(0, len(CLASSES), n)]
    proba = rng.dirichlet(np.ones(len(CLASSES)), n)
    right = rng.random(n) < 0.6          # make the model right more often than chance
    proba[right, np.searchsorted(CLASSES, y[right])] += 1.0
    return y, proba / proba.sum(axis=1, keepdims=True)


def skill_frame(n=200, seed=3):
    """A survey-shaped matrix: two questions, one of them not asked for some rows (NaN), education and years."""
    rng = np.random.default_rng(seed)
    lang = (rng.random((n, 6)) < 0.5).astype(float)
    misc = (rng.random((n, 4)) < 0.4).astype(float)
    misc[: n // 2] = np.nan                                  # the first half's year did not ask this question
    X = pd.DataFrame(np.hstack([lang, misc]),
                     columns=[f"LanguageHaveWorkedWith_L{i}" for i in range(6)]
                     + [f"MiscTechHaveWorkedWith_M{i}" for i in range(4)])
    X["EdLevel_Bachelor"] = (rng.random(n) < 0.5).astype(float)
    X["YearsCode"] = rng.integers(0, 30, n).astype(float)
    return X


SKILLS = [f"LanguageHaveWorkedWith_L{i}" for i in range(6)] + [f"MiscTechHaveWorkedWith_M{i}" for i in range(4)]


# --- metrics --------------------------------------------------------------------------------------------------------

def test_metrics_agree_with_scikit_learn():
    y, proba = toy_predictions()
    m = metrics(y, proba, CLASSES, "A")
    pred = CLASSES[proba.argmax(axis=1)]
    assert m["n"] == len(y)
    assert m["accuracy"] == pytest.approx(accuracy_score(y, pred))
    assert m["macro_f1"] == pytest.approx(f1_score(y, pred, average="macro", zero_division=0))
    assert m["top3"] == pytest.approx(top_k_accuracy_score(y, proba, k=3, labels=CLASSES))
    assert m["log_loss"] == pytest.approx(log_loss(y, proba, labels=CLASSES))
    assert m["baseline"] == pytest.approx((y == "A").mean())
    assert set(m["per_class"]) == set(CLASSES)
    assert m["per_class"]["B"]["support"] == int((y == "B").sum())


def test_metrics_with_fewer_than_five_classes_reports_top5_as_one():
    y, proba = toy_predictions()
    assert metrics(y, proba, CLASSES, "A")["top5"] == 1.0


def test_calibration_error_is_zero_for_perfectly_calibrated_predictions():
    # 10 rows at confidence 0.8 of which exactly 8 are right, 10 rows at 0.6 of which 6 are right
    conf = np.r_[np.full(10, 0.8), np.full(10, 0.6)]
    right = np.r_[np.ones(8), np.zeros(2), np.ones(6), np.zeros(4)].astype(bool)
    assert expected_calibration_error(conf, right) == pytest.approx(0.0, abs=1e-12)


def test_calibration_error_of_an_overconfident_model():
    conf = np.full(10, 0.9)
    right = np.r_[np.ones(5), np.zeros(5)].astype(bool)
    assert expected_calibration_error(conf, right) == pytest.approx(0.4)


def test_calibration_error_puts_confidence_one_in_the_last_bin():
    assert expected_calibration_error(np.array([1.0, 1.0]), np.array([True, True])) == pytest.approx(0.0)


# --- paired bootstrap ------------------------------------------------------------------------------------------------

def test_paired_bootstrap_of_a_model_against_itself_is_exactly_zero():
    y, proba = toy_predictions()
    result = paired_bootstrap(y, proba, proba.copy(), CLASSES, resamples=200)
    for metric in ("accuracy", "macro_f1", "top3"):
        assert result[metric] == {"diff": 0.0, "low": 0.0, "high": 0.0}


def test_paired_bootstrap_sees_a_clearly_better_model():
    y, proba = toy_predictions(n=600)
    perfect = np.eye(len(CLASSES))[np.searchsorted(CLASSES, y)] * 0.9 + 0.1 / len(CLASSES)
    result = paired_bootstrap(y, proba, perfect, CLASSES, resamples=300)
    a = metrics(y, proba, CLASSES, "A")
    assert result["accuracy"]["diff"] == pytest.approx(1.0 - a["accuracy"])
    assert 0 < result["accuracy"]["low"] <= result["accuracy"]["diff"] <= result["accuracy"]["high"]
    assert result["resamples"] == 300


def test_paired_bootstrap_is_repeatable_with_the_same_seed():
    y, proba = toy_predictions()
    _, other = toy_predictions(seed=9)
    assert paired_bootstrap(y, proba, other, CLASSES, resamples=100) == \
        paired_bootstrap(y, proba, other, CLASSES, resamples=100)


# --- thinning ---------------------------------------------------------------------------------------------------------

@pytest.mark.parametrize("mode", THIN_MODES)
@pytest.mark.parametrize("k", [0, 1, 3, 5])
def test_thin_keeps_at_most_k_ticks_only_removes_and_leaves_missing_cells_alone(k, mode):
    X = skill_frame()
    popularity = np.arange(len(SKILLS), dtype=float)
    original = X.copy()
    out = thin(X, k, mode, np.random.default_rng(1), SKILLS, popularity)
    before, after = X[SKILLS].to_numpy(), out[SKILLS].to_numpy()
    assert (np.nansum(after, axis=1) <= k).all()
    assert (np.nansum(after, axis=1) == np.minimum(np.nansum(before, axis=1), k)).all()   # keeps as many as it can
    assert np.array_equal(np.isnan(before), np.isnan(after))                               # NaN stays NaN
    ticked_after = np.nan_to_num(after) == 1
    assert not (ticked_after & (np.nan_to_num(before) != 1)).any()                         # never adds a tick
    assert out.drop(columns=SKILLS).equals(X.drop(columns=SKILLS))                         # other columns untouched
    assert X.equals(original)                                                              # input not modified


def test_thin_popular_keeps_the_most_common_skills():
    X = pd.DataFrame([[1.0, 1.0, 1.0, 0.0]], columns=["Q_a", "Q_b", "Q_c", "Q_d"])
    out = thin(X, 2, "popular", np.random.default_rng(0), ["Q_a", "Q_b", "Q_c", "Q_d"], np.array([5., 50., 20., 99.]))
    assert out.iloc[0].tolist() == [0.0, 1.0, 1.0, 0.0]


def test_thin_rejects_an_unknown_mode():
    with pytest.raises(ValueError):
        thin(skill_frame(), 3, "alphabetical", np.random.default_rng(0), SKILLS, np.ones(len(SKILLS)))


def test_thinned_sets_are_identical_on_every_call():
    X = skill_frame()
    rows = {2025: np.arange(0, 100), 2024: np.arange(100, 200)}
    first = thinned_sets(X, rows, SKILLS, np.ones(len(SKILLS)))
    second = thinned_sets(X, rows, SKILLS, np.ones(len(SKILLS)))
    assert list(first) == [(k, mode, year) for k in THIN_KS for mode in THIN_MODES for year in (2025, 2024)]
    for key in first:
        assert first[key].equals(second[key])


# --- cross-fitting -----------------------------------------------------------------------------------------------------

def toy_dataset(n=300, seed=5):
    rng = np.random.default_rng(seed)
    X = pd.DataFrame(rng.normal(size=(n, 3)), columns=["a", "b", "YearsCode"])
    y = np.where(X["a"] > 0.3, "A", np.where(X["b"] > 0, "B", "C"))
    year = np.where(np.arange(n) < n // 2, 2025, 2023)
    train_idx = {2025: np.arange(0, n // 2 - 30), 2023: np.arange(n // 2, n)}
    test_idx = {2025: np.arange(n // 2 - 30, n // 2)}
    return SimpleNamespace(X=X, y=y, year=year, train_idx=train_idx, test_idx=test_idx, questions="all",
                           country=np.full(n, "Kenya"),
                           train_rows=np.concatenate([train_idx[2025], train_idx[2023]]))


def test_cross_fit_never_fits_on_a_row_it_predicts_and_never_sees_test_rows():
    data = toy_dataset()
    seen = []

    def make_model(X, y, years):
        seen.append(set(X.index))
        return LogisticRegression(max_iter=500).fit(X, y)

    proba = cross_fit(make_model, data, folds=5)
    train = data.train_rows
    assert proba.shape == (len(train), 3)
    assert np.allclose(proba.sum(axis=1), 1.0)
    assert len(seen) == 5
    test = set(np.concatenate(list(data.test_idx.values())))
    for fitted_on in seen:
        assert not fitted_on & test
    # every training row is predicted by exactly one fold whose model did not see it
    assert set().union(*[set(train) - s for s in seen]) == set(train)


def test_cross_fit_is_repeatable():
    data = toy_dataset()
    make = lambda X, y, years: LogisticRegression(max_iter=500).fit(X, y)
    assert np.array_equal(cross_fit(make, data), cross_fit(make, data))


# --- slices ------------------------------------------------------------------------------------------------------------

def test_kenya_is_in_africa_and_the_survey_spellings_match():
    assert "Kenya" in AFRICA
    assert in_africa(np.array(["Kenya", "United Republic of Tanzania", "C�te d'Ivoire", "Côte d'Ivoire",
                               "Congo, Republic of the...", "India", "", None], dtype=object)).tolist() == \
        [True, True, True, True, True, False, False, False]


def test_a_small_slice_reports_its_size_only():
    y, proba = toy_predictions(n=MIN_SLICE_ROWS - 1)
    assert evaluate.slice_metrics(y, proba, CLASSES, "A") == {"n": MIN_SLICE_ROWS - 1}
    y, proba = toy_predictions(n=MIN_SLICE_ROWS)
    assert evaluate.slice_metrics(y, proba, CLASSES, "A")["accuracy"] >= 0


# --- evaluate end to end on a toy dataset -------------------------------------------------------------------------------

def test_evaluate_without_a_recipe_reports_early_career_as_not_run(tmp_path, monkeypatch):
    data = toy_dataset()
    monkeypatch.setattr(evaluate, "REPORT_DIR", str(tmp_path))
    model = LogisticRegression(max_iter=500).fit(data.X.iloc[data.train_rows], data.y[data.train_rows])
    report = evaluate.evaluate("toy", model.predict_proba, data, sets=("test", "early_career"))
    assert report["sets"]["early_career"] == {"status": "not run", "reason": "no recipe (make_model) was given"}
    assert report["sets"]["test"]["2025"]["n"] == 30
    assert (tmp_path / "toy.json").exists()


def test_early_career_leads_with_each_year_newest_first_and_labels_the_pool(tmp_path, monkeypatch, capsys):
    data = toy_dataset()
    monkeypatch.setattr(evaluate, "REPORT_DIR", str(tmp_path))
    monkeypatch.setattr(evaluate, "BOOTSTRAP_RESAMPLES", 50)
    make = lambda X, y, years: LogisticRegression(max_iter=500).fit(X, y)
    model = make(data.X.iloc[data.train_rows], data.y[data.train_rows], None)
    report = evaluate.evaluate("toy", model.predict_proba, data, sets=("early_career",), make_model=make)
    early = report["sets"]["early_career"]
    assert list(early) == ["by_year", "pooled"]
    assert list(early["by_year"]) == ["2025", "2023"]
    assert "pooled" in early["pooled"]["label"]
    assert early["pooled"]["n"] == sum(m["n"] for m in early["by_year"].values())
    printed = capsys.readouterr().out
    assert printed.index("  2025 ") < printed.index("  2023 ") < printed.index("  pooled ")


def test_option_fates_count_every_2026_option_and_the_model_options_it_offered(tmp_path):
    path = tmp_path / "survey_2026.csv"
    pd.DataFrame({"LanguagesHaveWorkedWith": ["Python;Nix", "Python", None],
                  "CloudPlatHaveWorkedWith": ["Docker / Docker Compose", None, "Helm"]}).to_csv(path, index=False)
    columns = ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_Go", "PlatformHaveWorkedWith_Docker",
               "PlatformHaveWorkedWith_Unity 3D", "MiscTechHaveWorkedWith_NumPy", "YearsCode"]
    out = evaluate.option_fates(str(path), columns)
    fates = {(f["question"], f["option"]): (f["ticks"], f["fate"]) for f in out["fates"]}
    assert fates == {("LanguagesHaveWorkedWith", "Python"): (2, "LanguageHaveWorkedWith_Python"),
                     ("LanguagesHaveWorkedWith", "Nix"): (1, "unmapped"),
                     ("CloudPlatHaveWorkedWith", "Docker / Docker Compose"): (1, "PlatformHaveWorkedWith_Docker"),
                     ("CloudPlatHaveWorkedWith", "Helm"): (1, "unmapped")}
    assert out["by_question"]["LanguageHaveWorkedWith"] == {"model_options": 2, "offered": 1, "missing": 1}
    assert out["by_question"]["PlatformHaveWorkedWith"] == {"model_options": 2, "offered": 1, "missing": 1}
    assert out["by_question"]["MiscTechHaveWorkedWith"] == {"model_options": 1, "offered": 0, "missing": 1}


def test_evaluate_reports_2026_as_not_run_without_the_file(tmp_path, monkeypatch):
    data = toy_dataset()
    monkeypatch.setattr(evaluate, "REPORT_DIR", str(tmp_path))
    model = LogisticRegression(max_iter=500).fit(data.X.iloc[data.train_rows], data.y[data.train_rows])
    report = evaluate.evaluate("toy", model.predict_proba, data, sets=("2026",), data_dir=str(tmp_path))
    assert report["sets"]["2026"]["status"] == "not run"


def test_a_2026_file_with_another_hash_is_refused(tmp_path):
    path = tmp_path / "survey_2026.csv"
    path.write_text("ResponseId,Role\n1,Developer, back-end\n")
    with pytest.raises(SystemExit):
        evaluate.score_2026(str(path), None, toy_dataset(), CLASSES)


# --- prior-adjusted bundles and the paired comparison -------------------------------------------------------------

def test_a_bundle_with_a_prior_adjustment_is_scored_through_it():
    from adjust import PriorAdjusted, adjust
    data = toy_dataset()
    model = LogisticRegression(max_iter=500).fit(data.X.iloc[data.train_rows], data.y[data.train_rows])
    assert evaluate.scorer({"model": model}) is model
    labels = [str(c) for c in model.classes_]
    lp = np.log([0.5, 0.3, 0.2])
    wrapped = evaluate.scorer({"model": model, "prior_adjust": {"classes": labels, "log_prior": lp, "tau": 0.3}})
    assert isinstance(wrapped, PriorAdjusted)
    X = data.X.iloc[:5]
    np.testing.assert_allclose(wrapped.predict_proba(X), adjust(model.predict_proba(X), lp, 0.3))
    with pytest.raises(SystemExit):
        evaluate.scorer({"model": model, "prior_adjust": {"classes": labels[::-1], "log_prior": lp, "tau": 0.3}})


def test_paired_comparison_against_the_same_model_is_zero_per_test_year(tmp_path, monkeypatch, capsys):
    data = toy_dataset()
    monkeypatch.setattr(evaluate, "REPORT_DIR", str(tmp_path))
    model = LogisticRegression(max_iter=500).fit(data.X.iloc[data.train_rows], data.y[data.train_rows])
    report = evaluate.evaluate("toy", model.predict_proba, data, sets=("test",), against=("same", model.predict_proba))
    paired = report["sets"]["paired"]
    assert paired["against"] == "same"
    for yr in report["sets"]["test"]:
        for key in ("accuracy", "macro_f1", "top3"):
            assert paired[yr][key] == {"diff": 0.0, "low": 0.0, "high": 0.0}
    assert "Paired against same" in capsys.readouterr().out


def test_without_against_there_is_no_paired_set(tmp_path, monkeypatch):
    data = toy_dataset()
    monkeypatch.setattr(evaluate, "REPORT_DIR", str(tmp_path))
    model = LogisticRegression(max_iter=500).fit(data.X.iloc[data.train_rows], data.y[data.train_rows])
    assert "paired" not in evaluate.evaluate("toy", model.predict_proba, data, sets=("test",))["sets"]


def test_the_plain_recipe_is_registered():
    assert set(evaluate.RECIPES) == {"shipped", "plain"}



def test_thinning_recomputes_count_columns():
    from features import COUNT_ALL, count_cells
    X = skill_frame()
    X = pd.concat([X, pd.DataFrame(count_cells(X), index=X.index)], axis=1)
    out = thin(X, 2, "random", np.random.default_rng(0), SKILLS, np.ones(len(SKILLS)))
    ticks = np.nansum(out[SKILLS].to_numpy(), axis=1)
    np.testing.assert_array_equal(out[COUNT_ALL].to_numpy(), ticks)
    assert (out[COUNT_ALL] <= 2).all() and (X[COUNT_ALL] > 2).any()



def test_thinned_wants_leave_the_thinned_skills_exactly_as_without_wants():
    X = skill_frame(n=120)
    wants = [f"LanguageWantToWorkWith_W{i}" for i in range(6)]
    for i, c in enumerate(wants):
        X[c] = (np.random.default_rng(i).random(len(X)) < 0.7).astype(float)
    rows = {2025: np.arange(60), 2024: np.arange(60, 120)}
    pop = np.ones(len(SKILLS))
    plain = thinned_sets(X, rows, SKILLS, pop)
    with_w = thinned_sets(X, rows, SKILLS, pop, want_columns=wants)
    for key in plain:
        pd.testing.assert_frame_equal(with_w[key][SKILLS], plain[key][SKILLS])
        k = key[0]
        assert (with_w[key][wants].sum(axis=1) <= k).all()
        assert not ((with_w[key][wants] == 1) & (X.iloc[rows[key[2]]][wants] != 1)).any().any()


def test_short_profile_table_buckets_by_skills_ticked():
    y, proba = toy_predictions(n=400)
    n_skills = np.arange(400) % 20
    table = evaluate.short_profile_table(y, proba, n_skills, CLASSES, "A")
    assert list(table) == ["0-2", "3", "4-5", "6-8", "9-12", "13+"]
    assert sum(m["n"] for m in table.values()) == 400
    assert table["3"]["n"] == 20 and table["13+"]["n"] == 140
    inside = n_skills == 3
    assert table["3"]["n"] < 30 or abs(table["3"]["accuracy"] - (CLASSES[proba[inside].argmax(1)] == y[inside]).mean()) < 1e-12


def test_bundle_recipe_carries_thin_copies_and_the_prior():
    from adjust import PriorAdjusted
    data = toy_dataset()
    meta = {"older_weight": 1.0, "weights": "none", "thin_copies": 1}
    seen = {}
    import train
    real = train.fit_model
    def spy(X, y, years, older_weight, weights="sqrt", thin_copies=0, hgb=None, skip_wants=0.0):
        seen.update(weights=weights, thin_copies=thin_copies)
        return LogisticRegression(max_iter=300).fit(X, y)
    train.fit_model = spy
    try:
        make = evaluate.bundle_recipe({"meta": meta, "prior_adjust": {"log_prior": [0.0, 0.0, 0.0], "tau": 0.3}})
        model = make(data.X.iloc[data.train_rows], data.y[data.train_rows], data.year[data.train_rows])
    finally:
        train.fit_model = real
    assert seen == {"weights": "none", "thin_copies": 1} and isinstance(model, PriorAdjusted)


def test_role_scores_compare_the_best_role_with_the_familys_most_common_role():
    role_family = {"back-end": "Web", "front-end": "Web", "full-stack": "Web", "mobile": "Mobile"}
    keys = ["back-end", "front-end", "full-stack", "mobile"]
    fam = np.array(["Web", "Web", "Web", "Web", "Mobile"])
    truth = np.array(["back-end", "front-end", "front-end", "full-stack", "mobile"])
    p = np.array([[0.5, 0.2, 0.2, 0.1],     # picks back-end: right
                  [0.1, 0.6, 0.2, 0.1],     # front-end: right
                  [0.6, 0.1, 0.2, 0.1],     # back-end: wrong
                  [0.1, 0.1, 0.1, 0.7],     # mobile is outside Web, so the pick inside Web is a tie broken to back-end
                  [0.1, 0.1, 0.1, 0.7]])
    out = evaluate.role_scores(fam, truth, keys, p, role_family, {"Web": "front-end", "Mobile": "mobile"})
    assert out["Mobile"] == {"n": 1, "single_role": True}
    assert out["Web"]["accuracy"] == 0.5 and out["Web"]["baseline"] == 0.5 and out["Web"]["gain"] == 0.0


def test_roles_set_is_not_run_for_a_family_model(tmp_path, monkeypatch):
    data = toy_dataset()
    monkeypatch.setattr(evaluate, "REPORT_DIR", str(tmp_path))
    model = LogisticRegression(max_iter=500).fit(data.X.iloc[data.train_rows], data.y[data.train_rows])
    report = evaluate.evaluate("toy", model.predict_proba, data, sets=("roles",))
    assert report["sets"]["roles"]["status"] == "not run"
