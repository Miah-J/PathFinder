"""Tests for calibrate.py: the temperature, the check by shown score and the 90% set. Synthetic data only.
Run from ml/:  python -m pytest tests/test_calibrate.py -v
"""
import json
import os
import sys

import numpy as np
import pytest
from sklearn.ensemble import HistGradientBoostingClassifier

ML = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ML)

import calibrate
from adjust import PriorAdjusted, Tempered, adjust
from calibrate import (band_table, calibration_file, close_sets, conformal_threshold, early_career, fit_temperature,
                       mass_above_true, set_coverage, shown_score, skills_table, target_met, tempered)


def overconfident(n=20000, k=4, seed=0, scale=3.0):
    """Rows whose true class is drawn from p, while the scores claim softmax(scale * log p): sharper than the truth."""
    rng = np.random.default_rng(seed)
    logits = rng.normal(size=(n, k)) * 1.5
    p = np.exp(logits) / np.exp(logits).sum(1, keepdims=True)
    true = np.array([rng.choice(k, p=row) for row in p])
    claimed = np.exp(scale * np.log(p))
    return claimed / claimed.sum(1, keepdims=True), true, p


def test_the_temperature_undoes_a_known_sharpening():
    claimed, true, _ = overconfident()
    t = fit_temperature(claimed, true)
    assert t == pytest.approx(3.0, rel=0.05)
    assert calibrate.mean_log_loss(tempered(claimed, t), true) < calibrate.mean_log_loss(claimed, true)


def test_a_temperature_keeps_every_row_in_order():
    claimed, _, _ = overconfident(n=500)
    for t in (0.3, 1.0, 2.7):
        out = tempered(claimed, t)
        assert np.array_equal(np.argsort(-out, axis=1, kind="stable"), np.argsort(-claimed, axis=1, kind="stable"))
        assert out.sum(1) == pytest.approx(np.ones(len(out)))


def test_temperature_one_changes_nothing():
    claimed, _, _ = overconfident(n=200)
    assert np.abs(tempered(claimed, 1.0) - claimed).max() < 1e-12


def test_the_shown_score_rounds_half_up():
    assert shown_score([0.0, 0.004, 0.005, 0.395, 0.3949, 0.999, 1.0]).tolist() == [0, 0, 1, 40, 39, 100, 100]


def test_bands_cover_0_to_100_and_flag_only_bands_with_200_rows():
    # 300 rows shown 95% and right 95% of the time; 100 rows shown 50% and right 20% of the time.
    rows = [[0.95, 0.05]] * 300 + [[0.5, 0.5]] * 100
    true = [0] * 285 + [1] * 15 + [0] * 20 + [1] * 80
    table = band_table(np.array(rows), np.array(true))
    assert [(b["min"], b["max"]) for b in table] == [(0, 40), (40, 60), (60, 80), (80, 90), (90, 100)]
    top, mid = table[4], table[1]
    assert top["n"] == 300 and top["checked"] and top["within"] and top["mean_shown"] == pytest.approx(0.95)
    assert top["top1_correct"] == pytest.approx(0.95)
    assert mid["n"] == 100 and not mid["checked"] and mid["gap"] == pytest.approx(-0.3)
    assert target_met(table)                      # the bad band has too few rows to count
    assert table[0]["n"] == 0 and table[0]["top1_correct"] is None


def test_a_score_of_100_falls_in_the_last_band_and_40_in_the_second():
    table = band_table(np.array([[1.0, 0.0], [0.40, 0.60]]), np.array([0, 1]))
    assert table[4]["n"] == 1 and table[2]["n"] == 1   # 0.60 shows 60: band 60-80
    table = band_table(np.array([[0.40, 0.35, 0.25]]), np.array([0]))
    assert table[1]["n"] == 1


def test_a_band_out_of_tolerance_fails_the_target():
    rows = np.array([[0.95, 0.05]] * 250)
    true = np.array([0] * 200 + [1] * 50)        # right 80% at a shown 95%
    table = band_table(rows, true)
    assert table[4]["checked"] and not table[4]["within"] and not target_met(table)


def test_mass_above_true_sums_the_families_ranked_higher():
    p = np.array([[0.5, 0.3, 0.2], [0.5, 0.3, 0.2], [0.5, 0.3, 0.2], [0.4, 0.4, 0.2]])
    assert mass_above_true(p, np.array([0, 1, 2, 1])) == pytest.approx([0.0, 0.5, 0.8, 0.4])


def test_close_sets_follow_the_app_rule_the_family_that_reaches_the_threshold_is_kept():
    p = np.array([[0.5, 0.3, 0.2], [0.95, 0.03, 0.02], [0.3, 0.5, 0.2]])
    keep = close_sets(p, 0.8)
    assert keep.tolist() == [[True, True, False], [True, False, False], [True, True, False]]
    keep = close_sets(p, 0.81)
    assert keep[0].tolist() == [True, True, True]
    assert close_sets(p, 1.0).sum(1).tolist() == [3, 3, 3]


def app_close_set(scores, threshold):
    """MatchEngine.closeSet, as written in Kotlin, for one row."""
    ranked = sorted(range(len(scores)), key=lambda c: -scores[c])
    out, covered = [], 0.0
    for c in ranked:
        out.append(c)
        covered += scores[c] * 100 / 100
        if covered >= threshold:
            break
    return out


def test_close_sets_equal_the_app_loop_on_random_rows():
    claimed, true, _ = overconfident(n=3000, k=6, seed=3)
    t = conformal_threshold(claimed, true)
    keep = close_sets(claimed, t)
    for row, k in zip(claimed, keep):
        assert sorted(app_close_set(list(row), t)) == np.flatnonzero(k).tolist()


def test_the_conformal_threshold_covers_90_percent_of_fresh_rows():
    claimed, true, _ = overconfident(n=40000, k=6, seed=1, scale=1.0)
    fit, check = slice(0, 20000), slice(20000, None)
    t = conformal_threshold(claimed[fit], true[fit])
    assert 0 < t <= 1
    covered, size, sizes = set_coverage(claimed[check], true[check], t)
    assert 0.885 <= covered <= 0.915
    assert 1 <= size <= 6 and sum(sizes.values()) == 20000
    covered_fit, _, _ = set_coverage(claimed[fit], true[fit], t)
    assert covered_fit >= 0.9                      # the (n + 1) correction: at least 90% on its own rows


def test_the_threshold_lies_strictly_between_order_statistics():
    claimed, true, _ = overconfident(n=999, k=5, seed=2)
    s = np.sort(mass_above_true(claimed, true))
    t = conformal_threshold(claimed, true)
    k = int(np.ceil(1000 * 0.9))
    assert s[k - 1] < t < s[k]


def test_a_tiny_sample_gives_threshold_one():
    p = np.array([[0.6, 0.4], [0.7, 0.3]])
    assert conformal_threshold(p, np.array([0, 1])) == 1.0


def test_skills_table_buckets_from_3_and_counts_top3():
    p = np.tile([0.4, 0.3, 0.2, 0.1], (6, 1))
    table = skills_table(p, np.array([0, 3, 0, 2, 1, 0]), np.array([2, 3, 4, 7, 12, 40]))
    assert [r["skills"] for r in table] == ["3", "4-5", "6-8", "9-12", "13+"]
    assert [r["n"] for r in table] == [1, 1, 1, 1, 1]            # the 2-skill row is left out
    assert table[0]["top1_correct"] == 0.0 and table[0]["top3_correct"] == 0.0
    assert table[2]["top3_correct"] == 1.0 and table[4]["top1_correct"] == 1.0


def test_early_career_is_per_year_newest_first_with_n():
    p = np.tile([0.6, 0.4], (6, 1))
    out = early_career(p, np.array([0, 1, 0, 0, 1, 0]), np.array([0, 2, 3, 1, 2, 9]),
                       np.array([2024, 2024, 2024, 2025, 2025, 2025]), resamples=50)
    assert list(out) == ["2025", "2024"]
    assert out["2025"]["n"] == 2 and out["2025"]["top1_correct"] == 0.5
    assert out["2024"]["n"] == 2 and out["2024"]["top1_correct"] == 0.5
    assert out["2025"]["max_years"] == 2 and len(out["2025"]["top1_interval95"]) == 2


def test_the_calibration_file_keeps_version_1_keys_for_the_app():
    bands = band_table(np.array([[0.95, 0.05]] * 10), np.array([0] * 10))
    early = {"2025": {"max_years": 2, "n": 5, "top1_correct": 0.6, "top3_correct": 0.9, "top1_interval95": [0.2, 1.0]}}
    f = calibration_file("v", 1.1, bands, 0.9, {"2025": []}, early, 2025, {})
    assert f["version"] == 2 and f["model_version"] == "v" and f["set_threshold"] == 0.9
    assert set(f["bands"][0]) >= {"min", "max", "top1_correct", "n"}
    assert f["early_career"] == {"max_years": 2, "top1_correct": 0.6, "n": 5, "year": 2025}
    assert 0 < f["set_threshold"] <= 1


def test_by_skill_count_has_the_apps_shape_and_buckets():
    skills = {"2025": [{"skills": "3", "min": 3, "max": 3, "n": 87, "top1_correct": 0.70, "top3_correct": 0.94},
                       {"skills": "13+", "min": 13, "max": None, "n": 2853, "top1_correct": 0.79, "top3_correct": 0.97}]}
    early = {"2025": {"max_years": 2, "n": 5, "top1_correct": 0.6}}
    f = calibration_file("v", 1.0, [], 0.9, skills, early, 2025, {})
    assert f["by_skill_count"] == [{"min": 3, "max": 3, "top1_correct": 0.70, "n": 87},
                                   {"min": 13, "max": None, "top1_correct": 0.79, "n": 2853}]
    assert "early_career_set_coverage" not in f


def gate_report():
    years = {"0-2": {"n": 117, "coverage": 0.838, "mean_set_size": 2.4, "in_check": False}}
    sets = {name: {"bands": [{"min": 0, "max": 40, "n": 10, "mean_shown": 0.3, "top1_correct": 0.3}],
                   "skills": [{"skills": "3", "min": 3, "max": 3, "n": 1, "top1_correct": 1.0, "top3_correct": 1.0}],
                   "coverage_by_years": years} for name in ("2025", "2024", "2026", "2026_asked")}
    return {"model_version": "v", "population": "all", "temperature": 0.85, "set_threshold": 0.77, "sets": sets,
            "early_career": {"2025": {"max_years": 2, "n": 5, "top1_correct": 0.6, "top3_correct": 0.9,
                                      "top1_interval95": [0.2, 1.0]}}}


def test_the_file_is_rebuilt_from_a_gate_report_alone(tmp_path):
    out = tmp_path / "calibration.json"
    calibrate.main(["file", "--report", str(_write(tmp_path / "r.json", gate_report())), "--out", str(out)])
    f = json.loads(out.read_text(encoding="utf-8"))
    assert f["model_version"] == "v" and f["temperature"] == 0.85 and f["set_threshold"] == 0.77
    assert f["by_skill_count"] == [{"min": 3, "max": 3, "top1_correct": 1.0, "n": 1}]
    cov = f["early_career_set_coverage"]
    assert cov["max_years"] == 2 and cov["coverage"] == 0.838 and cov["n"] == 117 and cov["set"] == "2025"
    assert set(cov["by_set"]) == {"2025", "2024", "2026", "2026_asked"}


def _write(path, obj):
    path.write_text(json.dumps(obj), encoding="utf-8")
    return path


def toy_model(seed=0):
    rng = np.random.default_rng(seed)
    X = rng.integers(0, 2, size=(600, 5)).astype(float)
    X[rng.random(X.shape) < 0.1] = np.nan
    y = np.array(["a", "b", "c"])[(np.nan_to_num(X[:, 0]) + np.nan_to_num(X[:, 1]) + rng.integers(0, 2, 600)).astype(int) % 3]
    return HistGradientBoostingClassifier(max_iter=15, random_state=0).fit(X, y), X


def test_tempered_scoring_keeps_the_prior_adjusted_order_and_equals_the_formula():
    model, X = toy_model()
    log_prior = np.log([0.6, 0.3, 0.1])
    adjusted = PriorAdjusted(model, log_prior, 0.3).predict_proba(X)
    warm = Tempered(model, log_prior, 0.3, 1.7).predict_proba(X)
    assert np.array_equal(adjusted.argmax(1), warm.argmax(1))
    z = (model.decision_function(X) - 0.3 * log_prior) / 1.7
    expected = np.exp(z - z.max(1, keepdims=True))
    assert np.abs(warm - expected / expected.sum(1, keepdims=True)).max() < 1e-12
    assert np.abs(Tempered(model, log_prior, 0.3, 1.0).predict_proba(X) - adjust(model.predict_proba(X), log_prior,
                                                                               0.3)).max() < 1e-12
    with pytest.raises(ValueError):
        Tempered(model, log_prior, 0.3, 0.0)


def test_evaluate_scores_a_calibrated_bundle_through_the_temperature():
    import evaluate
    model, X = toy_model()
    labels = [str(c) for c in model.classes_]
    lp = np.log([0.6, 0.3, 0.1]).tolist()
    bundle = {"model": model, "prior_adjust": {"classes": labels, "log_prior": lp, "tau": 0.3},
              "calibration": {"kind": "temperature", "temperature": 1.4}}
    out = evaluate.scorer(bundle)
    assert isinstance(out, Tempered) and out.temperature == 1.4
    with pytest.raises(SystemExit):
        evaluate.scorer({**bundle, "calibration": {"kind": "isotonic"}})


def test_the_wants_population_is_rows_with_at_least_one_want_pick():
    import pandas as pd
    X = pd.DataFrame({"LanguageHaveWorkedWith_Python": [1, 1, 0, 1],
                      "LanguageWantToWorkWith_Python": [1, 0, np.nan, 0],
                      "DatabaseWantToWorkWith_Redis": [0, 0, np.nan, 1], "YearsCode": [1, 2, 3, 4]})
    assert calibrate.population_mask(X, "wants_answered").tolist() == [True, False, False, True]
    assert calibrate.population_mask(X, "all").all()
    with pytest.raises(SystemExit):
        calibrate.population_mask(X.drop(columns=["LanguageWantToWorkWith_Python", "DatabaseWantToWorkWith_Redis"]),
                                  "wants_answered")
