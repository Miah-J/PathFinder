"""Thinned training copies, so the model also learns from short profiles (a student who picks 3 to 15 skills).

thinned_copies adds n_copies copies of every training row. Each copy keeps at most k of the row's ticked have-skills,
k drawn per row from K_RANGE; a random half of the rows keep k at random, the other half keep their k most common
skills (popularity = tick counts over the rows passed in, so inside a cross-fit fold it is that fold's rows). When the
rows have want-to-work-with columns, each copy also keeps at most the same k of its want answers, chosen at random and
independently of the skills. Only ticks are removed: a 0 stays 0 and a missing cell stays missing. Labels and sample
weights are the original row's; count columns, if any, are recomputed. The test rows are never augmented.
"""
import numpy as np
import pandas as pd

from features import QUESTION_COLS, WANT_COLS, with_counts

K_RANGE = (3, 15)   # inclusive


def _columns(X, questions):
    return [c for c in X.columns if any(c.startswith(q + "_") for q in questions)]


def keep_at_most(cells, k, scores):
    """cells with every row's ticks beyond its k highest-scored ones set to 0. k: one number per row."""
    cells = np.array(cells, dtype=float, copy=True)
    ticked = cells == 1
    score = np.where(ticked, scores, -np.inf)
    rank = np.argsort(np.argsort(-score, axis=1, kind="stable"), axis=1, kind="stable")
    cells[ticked & (rank >= np.asarray(k)[:, None])] = 0.0
    return cells


def thinned_copies(X, y, weights, n_copies, rng, k_range=K_RANGE, skip_wants=0.0):
    """(X, y, weights) followed by n_copies thinned copies of every row (see the module docstring).

    skip_wants: in that share of each copy's rows (chosen at random), every want column is set to missing, as for a
    student who skipped the Interests step.
    """
    if n_copies <= 0:
        return X, y, weights
    have, want = _columns(X, QUESTION_COLS), _columns(X, WANT_COLS)
    popularity = np.nan_to_num(X[have].to_numpy(dtype=float)).sum(axis=0)
    base_have = X[have].to_numpy(dtype=float)
    base_want = X[want].to_numpy(dtype=float) if want else None
    copies = []
    n = len(X)
    for _ in range(n_copies):
        k = rng.integers(k_range[0], k_range[1] + 1, n)
        popular = np.zeros(n, dtype=bool)
        popular[rng.permutation(n)[: n // 2]] = True
        noise = rng.random(base_have.shape)
        scores = np.where(popular[:, None], popularity[None, :] + noise, noise)
        copy = X.copy()
        copy[have] = keep_at_most(base_have, k, scores)
        if want:
            copy[want] = keep_at_most(base_want, k, rng.random(base_want.shape))
            if skip_wants > 0:
                skipped = rng.random(n) < skip_wants
                copy.loc[copy.index[skipped], want] = np.nan
        copies.append(with_counts(copy))
    out = pd.concat([X, *copies], ignore_index=True)
    return out, np.tile(np.asarray(y), n_copies + 1), np.tile(np.asarray(weights), n_copies + 1)
