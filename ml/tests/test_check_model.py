"""Tests for the pure helpers in check_model.py (the audit itself needs the real survey files and runs for minutes).
Run from ml/:  .venv/Scripts/python -m pytest tests/test_check_model.py -v
"""
import json
import os
import sys

import numpy as np
import pytest
from sklearn.metrics import f1_score

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from check_model import EARLY_CAREER_MAX_YEARS, SCORE_BANDS, calibration_export, macro_f1_from_codes, shown_percent


def test_fast_macro_f1_agrees_with_scikit_learn():
    rng = np.random.default_rng(1)
    true = rng.integers(0, 6, 500)
    pred = np.where(rng.random(500) < 0.6, true, rng.integers(0, 6, 500))
    assert macro_f1_from_codes(true, pred, 6) == pytest.approx(f1_score(true, pred, average="macro"), abs=1e-12)


def test_a_class_that_is_never_predicted_scores_zero_instead_of_failing():
    true = np.array([0, 0, 1, 1, 2, 2])
    pred = np.array([0, 0, 1, 1, 0, 0])   # class 2 is never predicted: its F1 is 0
    assert macro_f1_from_codes(true, pred, 3) == pytest.approx(
        f1_score(true, pred, average="macro", zero_division=0), abs=1e-12)


def _export(top, right, years):
    return calibration_export(np.array(top), np.array(right), np.array(years), "test-version", 2025)


def test_calibration_bands_cover_0_to_100_with_no_gap():
    rng = np.random.default_rng(3)
    top = rng.uniform(0.17, 1.0, 2000)
    out = _export(top, rng.random(2000) < top, rng.integers(0, 20, 2000))
    bands = out["bands"]
    assert [(b["min"], b["max"]) for b in bands] == SCORE_BANDS
    assert bands[0]["min"] == 0 and bands[-1]["max"] == 100
    assert all(a["max"] == b["min"] for a, b in zip(bands, bands[1:]))
    assert sum(b["n"] for b in bands) == 2000   # every row lands in exactly one band


def test_calibration_figures_are_probabilities_and_the_file_is_plain_json():
    rng = np.random.default_rng(4)
    top = rng.uniform(0.17, 1.0, 1000)
    out = _export(top, rng.random(1000) < top, rng.integers(0, 20, 1000))
    for band in out["bands"] + [out["early_career"]]:
        assert 0.0 <= band["top1_correct"] <= 1.0
    assert out["model_version"] == "test-version" and out["test_year"] == 2025
    assert json.loads(json.dumps(out)) == out   # no numpy types left in it


def test_a_score_sits_in_the_band_the_app_would_show_it_in():
    # serve.py rounds to one decimal and the app rounds that half up, so 39.96 is shown as 40 and belongs above 40.
    assert shown_percent([0.3996, 0.4, 0.599, 0.6, 0.995, 1.0]).tolist() == [40, 40, 60, 60, 100, 100]
    top = [0.0, 0.39, 0.3996, 0.59, 0.6, 0.89, 0.9, 1.0]
    out = _export(top, [True] * 8, [5] * 8)
    assert [b["n"] for b in out["bands"]] == [2, 2, 1, 1, 2]


def test_early_career_uses_the_same_rows_with_two_years_or_fewer():
    out = _export([0.5] * 6, [True, False, True, True, False, False], [0, 1, 2, 3, 10, 20])
    assert out["early_career"] == {"max_years": EARLY_CAREER_MAX_YEARS, "top1_correct": round(2 / 3, 4), "n": 3}


def test_a_band_with_no_rows_has_a_null_figure_instead_of_failing():
    out = _export([0.5, 0.5], [True, False], [4, 4])
    empty = [b for b in out["bands"] if b["n"] == 0]
    assert empty and all(b["top1_correct"] is None for b in empty)
    assert out["early_career"] == {"max_years": EARLY_CAREER_MAX_YEARS, "top1_correct": None, "n": 0}


def test_the_shipped_calibration_file_describes_the_shipped_model():
    # Fails after a retrain until check_model.py --export-calibration has been run again (see ml/README.md).
    import joblib
    ml_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    bundle = joblib.load(os.path.join(ml_dir, "models", "pathfinder_model.joblib"))   # a bundle this team trained
    path = os.path.join(os.path.dirname(ml_dir), "app", "src", "main", "assets", "calibration.json")
    with open(path, encoding="utf-8") as f:
        shipped = json.load(f)
    assert shipped["model_version"] == bundle["meta"]["model_version"]
    assert [(b["min"], b["max"]) for b in shipped["bands"]] == SCORE_BANDS
    assert shipped["early_career"]["max_years"] == EARLY_CAREER_MAX_YEARS
