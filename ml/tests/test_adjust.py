"""Tests for adjust.py: the prior adjustment applied after an unweighted model, and the rule that chooses tau.

All synthetic data. Run from ml/:  python -m pytest tests/test_adjust.py -v
"""
import os
import sys

import numpy as np
import pytest
from sklearn.metrics import accuracy_score, f1_score

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from adjust import TAU_GRID, ACCURACY_SLACK, PriorAdjusted, adjust, choose_tau, log_prior_of

CLASSES = np.array(["a", "b", "c"])


def random_proba(n, k, seed=0):
    p = np.random.default_rng(seed).random((n, k)) + 0.01
    return p / p.sum(axis=1, keepdims=True)


def test_tau_zero_returns_the_input():
    p = random_proba(50, 3)
    lp = np.log([0.7, 0.2, 0.1])
    np.testing.assert_allclose(adjust(p, lp, 0.0), p)


@pytest.mark.parametrize("tau", [0.0, 0.2, 0.35, 0.6, 1.0])
def test_rows_still_sum_to_one(tau):
    out = adjust(random_proba(200, 3, seed=1), np.log([0.7, 0.2, 0.1]), tau)
    np.testing.assert_allclose(out.sum(axis=1), 1.0)
    assert (out >= 0).all()


def test_a_class_with_a_small_prior_gains_and_the_largest_loses():
    p = random_proba(100, 3, seed=2)
    out = adjust(p, np.log([0.7, 0.2, 0.1]), 0.5)
    assert (out[:, 2] > p[:, 2]).all()      # smallest prior gains on every row
    assert (out[:, 0] < p[:, 0]).all()      # largest prior loses on every row


def test_adjust_matches_the_formula_p_times_prior_to_the_minus_tau():
    p = np.array([[0.6, 0.3, 0.1]])
    prior = np.array([0.5, 0.3, 0.2])
    expected = p * prior ** -0.4
    np.testing.assert_allclose(adjust(p, np.log(prior), 0.4), expected / expected.sum())


def test_a_uniform_prior_changes_nothing():
    p = random_proba(20, 3, seed=3)
    np.testing.assert_allclose(adjust(p, np.log(np.full(3, 1 / 3)), 0.6), p)


def test_adjust_keeps_a_zero_probability_at_zero():
    out = adjust(np.array([[1.0, 0.0, 0.0]]), np.log([0.7, 0.2, 0.1]), 0.5)
    np.testing.assert_allclose(out, [[1.0, 0.0, 0.0]])


def test_log_prior_of_counts_each_class_in_class_order():
    lp = log_prior_of(np.array(["b", "a", "a", "c", "a", "b"]), CLASSES)
    np.testing.assert_allclose(np.exp(lp), [3 / 6, 2 / 6, 1 / 6])


def test_grid_is_zero_to_point_six_in_steps_of_point_zero_five():
    assert len(TAU_GRID) == 13 and TAU_GRID[0] == 0.0 and abs(TAU_GRID[-1] - 0.6) < 1e-9
    assert ACCURACY_SLACK == 0.015


def imbalanced_case(n=4000, seed=0):
    """A 3-class problem with priors 0.8 / 0.15 / 0.05 and noisy, prior-dominated probabilities, so a moderate tau lifts
    macro F1 while a large tau costs accuracy."""
    rng = np.random.default_rng(seed)
    prior = np.array([0.8, 0.15, 0.05])
    y_idx = rng.choice(3, size=n, p=prior)
    signal = np.eye(3)[y_idx] * 1.2 + rng.normal(0, 1.0, (n, 3))
    logits = signal + np.log(prior)
    p = np.exp(logits - logits.max(axis=1, keepdims=True))
    return p / p.sum(axis=1, keepdims=True), CLASSES[y_idx], np.log(prior)


def scores(p, y):
    pred = CLASSES[p.argmax(axis=1)]
    return accuracy_score(y, pred), f1_score(y, pred, labels=CLASSES, average="macro", zero_division=0)


def test_choose_tau_follows_the_rule_on_the_grid():
    p, y, lp = imbalanced_case()
    tau = choose_tau(p, y, CLASSES, lp)
    acc0, _ = scores(p, y)
    table = {round(t, 2): scores(adjust(p, lp, t), y) for t in TAU_GRID}
    eligible = {t: f1 for t, (acc, f1) in table.items() if acc >= acc0 - ACCURACY_SLACK - 1e-12}
    best = max(eligible.values())
    assert round(tau, 2) in eligible
    assert eligible[round(tau, 2)] == best
    assert round(tau, 2) == min(t for t, f1 in eligible.items() if f1 == best)   # ties go to the smaller tau
    assert tau > 0   # in this case the adjustment is worth something


def test_choose_tau_never_picks_a_tau_that_costs_more_than_the_slack():
    p, y, lp = imbalanced_case(seed=4)
    tau = choose_tau(p, y, CLASSES, lp)
    acc0, _ = scores(p, y)
    acc, _ = scores(adjust(p, lp, tau), y)
    assert acc >= acc0 - ACCURACY_SLACK - 1e-12
    # and some larger tau on the grid would have broken the rule, so the slack is what stopped it
    assert any(scores(adjust(p, lp, t), y)[0] < acc0 - ACCURACY_SLACK for t in TAU_GRID)


def test_choose_tau_returns_zero_when_the_classes_are_balanced():
    rng = np.random.default_rng(5)
    y_idx = rng.integers(0, 3, 600)
    p = np.eye(3)[y_idx] * 0.6 + 0.4 / 3
    assert choose_tau(p, CLASSES[y_idx], CLASSES, np.log(np.full(3, 1 / 3))) == 0.0


def test_choose_tau_accepts_a_custom_grid():
    p, y, lp = imbalanced_case()
    assert choose_tau(p, y, CLASSES, lp, grid=[0.0]) == 0.0


class Fixed:
    classes_ = CLASSES

    def __init__(self, p):
        self.p = p

    def predict_proba(self, X):
        return self.p


def test_prior_adjusted_wraps_a_model():
    p = random_proba(10, 3, seed=6)
    lp = np.log([0.7, 0.2, 0.1])
    wrapped = PriorAdjusted(Fixed(p), lp, 0.35)
    np.testing.assert_allclose(wrapped.predict_proba(None), adjust(p, lp, 0.35))
    assert list(wrapped.classes_) == list(CLASSES)
