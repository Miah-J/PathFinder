"""Tests for augment.py: thinned training copies for short profiles. Synthetic data only.

Run from ml/:  python -m pytest tests/test_augment.py -v
"""
import os
import sys

import numpy as np
import pandas as pd
import pytest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from augment import K_RANGE, keep_at_most, thinned_copies
from features import COUNT_ALL, count_cells

HAVE = [f"LanguageHaveWorkedWith_L{i}" for i in range(12)] + [f"PlatformHaveWorkedWith_P{i}" for i in range(8)]
WANT = [f"LanguageWantToWorkWith_W{i}" for i in range(20)]


def frame(n=400, seed=0, p_tick=None, wants=False):
    """Rows with ticks over 20 have options, some cells missing, education and years; option j is ticked with a
    probability that falls with j, so popularity has a clear order."""
    rng = np.random.default_rng(seed)
    p = np.linspace(0.9, 0.2, len(HAVE)) if p_tick is None else np.full(len(HAVE), p_tick)
    have = (rng.random((n, len(HAVE))) < p).astype(float)
    have[: n // 4, 12:] = np.nan                     # a quarter of the rows were not asked about platforms
    X = pd.DataFrame(have, columns=HAVE)
    if wants:
        X[WANT] = (rng.random((n, len(WANT))) < 0.7).astype(float)
    X["EdLevel_Bachelor"] = (rng.random(n) < 0.5).astype(float)
    X["YearsCode"] = rng.integers(0, 30, n).astype(float)
    y = np.array(["a", "b", "c", "d"])[rng.integers(0, 4, n)]
    w = rng.random(n) + 0.5
    return X, y, w


def copies_of(X, out, n_copies, c):
    n = len(X)
    return out.iloc[n * (c + 1): n * (c + 2)].reset_index(drop=True)


def test_keep_at_most_keeps_the_highest_scored_ticks_and_never_touches_zeros_or_missing():
    cells = np.array([[1, 1, 1, 0, np.nan], [1, np.nan, 1, 1, 1]], dtype=float)
    scores = np.array([[5, 4, 3, 9, 9], [1, 9, 2, 3, 4]], dtype=float)
    out = keep_at_most(cells, np.array([2, 2]), scores)
    np.testing.assert_array_equal(out[0], [1, 1, 0, 0, np.nan])
    np.testing.assert_array_equal(out[1], [0, np.nan, 0, 1, 1])


def test_copies_follow_the_originals_with_the_same_labels_and_weights():
    X, y, w = frame()
    out, y2, w2 = thinned_copies(X, y, w, 2, np.random.default_rng(42))
    assert len(out) == len(y2) == len(w2) == 3 * len(X)
    pd.testing.assert_frame_equal(out.iloc[: len(X)].reset_index(drop=True), X.reset_index(drop=True))
    np.testing.assert_array_equal(y2, np.tile(y, 3))
    np.testing.assert_array_equal(w2, np.tile(w, 3))
    assert list(out.columns) == list(X.columns)


@pytest.mark.parametrize("c", [0, 1])
def test_a_copy_only_removes_ticks_and_keeps_between_3_and_15(c):
    X, y, w = frame()
    out, _, _ = thinned_copies(X, y, w, 2, np.random.default_rng(42))
    copy = copies_of(X, out, 2, c)
    orig = X[HAVE].to_numpy()
    new = copy[HAVE].to_numpy()
    np.testing.assert_array_equal(np.isnan(new), np.isnan(orig))            # missing stays missing
    assert not ((new == 1) & (orig != 1)).any()                             # no tick added
    assert not ((orig == 0) & (new != 0)).any()                             # a 0 stays 0
    kept, had = np.nansum(new, axis=1), np.nansum(orig, axis=1)
    assert (kept <= K_RANGE[1]).all()
    assert (kept >= np.minimum(had, K_RANGE[0])).all()
    pd.testing.assert_frame_equal(copy[["EdLevel_Bachelor", "YearsCode"]], X[["EdLevel_Bachelor", "YearsCode"]])


def test_k_covers_3_to_15_when_every_row_has_more_ticks_than_that():
    X, y, w = frame(n=2000, p_tick=1.0)
    X = X.fillna(1.0)
    out, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(1))
    kept = copies_of(X, out, 1, 0)[HAVE].sum(axis=1)
    assert set(kept.astype(int)) == set(range(K_RANGE[0], K_RANGE[1] + 1))


def test_about_half_the_rows_keep_their_most_common_skills():
    X, y, w = frame(n=3000)
    out, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(2))
    popularity = np.nan_to_num(X[HAVE].to_numpy()).sum(axis=0)
    orig, new = X[HAVE].to_numpy(), copies_of(X, out, 1, 0)[HAVE].to_numpy()
    cut = np.nansum(new, axis=1) < np.nansum(orig, axis=1)
    matches = []
    for r in np.flatnonzero(cut):
        ticked = np.flatnonzero(orig[r] == 1)
        k = int(np.nansum(new[r]))
        top = set(ticked[np.argsort(-popularity[ticked], kind="stable")][:k])
        matches.append(set(np.flatnonzero(new[r] == 1)) == top)
    assert 0.45 < np.mean(matches) < 0.65   # popular rows always match; a random row rarely does


def test_wants_are_thinned_independently_to_the_same_k():
    X, y, w = frame(n=600, p_tick=1.0, wants=True)
    X = X.fillna(1.0)
    X[WANT] = 1.0
    out, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(3))
    copy = copies_of(X, out, 1, 0)
    np.testing.assert_array_equal(copy[HAVE].sum(axis=1), copy[WANT].sum(axis=1))   # same k for both
    # independent choice: the kept want positions do not mirror the kept have positions
    same = (copy[HAVE[:12]].to_numpy() == copy[WANT[:12]].to_numpy()).all(axis=1).mean()
    assert same < 0.2


def test_count_columns_are_recomputed_for_the_copies():
    X, y, w = frame()
    X = pd.concat([X, pd.DataFrame(count_cells(X), index=X.index)], axis=1)
    out, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(4))
    copy = copies_of(X, out, 1, 0)
    np.testing.assert_array_equal(copy[COUNT_ALL].to_numpy(), np.nansum(copy[HAVE].to_numpy(), axis=1))


def test_the_same_generator_seed_gives_the_same_copies_and_zero_copies_returns_the_input():
    X, y, w = frame()
    a, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(7))
    b, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(7))
    pd.testing.assert_frame_equal(a, b)
    same, y0, w0 = thinned_copies(X, y, w, 0, np.random.default_rng(7))
    assert same is X and y0 is y and w0 is w



def test_skip_wants_blanks_the_wants_of_that_share_of_copy_rows_only():
    X, y, w = frame(n=2000, wants=True)
    out, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(5), skip_wants=0.5)
    copy = copies_of(X, out, 1, 0)
    blank = copy[WANT].isna().all(axis=1)
    assert 0.45 < blank.mean() < 0.55
    pd.testing.assert_frame_equal(out.iloc[: len(X)].reset_index(drop=True), X.reset_index(drop=True))
    assert not copy.loc[blank, HAVE].isna().all(axis=1).all()      # skills stay
    same, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(5))
    plain, _, _ = thinned_copies(X, y, w, 1, np.random.default_rng(5), skip_wants=0.0)
    pd.testing.assert_frame_equal(same, plain)
