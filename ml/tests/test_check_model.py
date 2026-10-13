"""Tests for the pure helpers in check_model.py (the audit itself needs the real survey files and runs for minutes).
Run from ml/:  .venv/Scripts/python -m pytest tests/test_check_model.py -v
"""
import os
import sys

import numpy as np
import pytest
from sklearn.metrics import f1_score

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from check_model import macro_f1_from_codes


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
