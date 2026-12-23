# Prototype behind the evidence table in docs/superpowers/plans/2026-11-10-all-out-master-plan.md (10 Nov 2026).
# Run from ml/:  .venv/Scripts/python experiments/prototypes/all_out_probe_sparse.py   (run all_out_probe_base.py first: it
# builds the cached matrix the other two read). Exploratory: test rows were looked at once per variant.
"""Probe C: how good is the model on short profiles (3 to 12 skills), and does training on thinned copies help?

Survey respondents tick many options; app users pick few. Test rows are thinned to at most k ticked skills, either at
random or keeping the respondent's k most common skills ("popular": people name the mainstream things first).
Exploratory only. The cache read below is this session's own file, written by all_out_probe_base.py.
"""
import os
import pickle
import sys
import tempfile
import time

ML = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
SCRATCH = tempfile.gettempdir()
sys.path.insert(0, ML)
os.chdir(ML)

import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, top_k_accuracy_score

import train

data = pickle.load(open(os.path.join(SCRATCH, "pathfinder_all_out_probe.pkl"), "rb"))   # own cache from all_out_probe_base.py
X0, y, year = data.X, data.y, data.year
tr = data.train_rows
cols = list(X0.columns)
skill_idx = np.array([i for i, c in enumerate(cols) if train.split_column(c)])
popularity = np.nan_to_num(X0.iloc[tr].to_numpy()[:, skill_idx]).sum(0)
rng = np.random.default_rng(7)


def thin(A, k, mode):
    """Copy of A (rows x all columns) where each row keeps at most k[r] ticked skills. NaN cells stay NaN."""
    A = A.copy()
    k = np.broadcast_to(np.asarray(k), (len(A),))
    for start in range(0, len(A), 20000):
        part = A[start:start + 20000]
        sub = part[:, skill_idx]
        ticked = sub == 1
        score = rng.random(sub.shape) if mode == "random" else popularity[None, :] + rng.random(sub.shape)
        score[~ticked] = -1.0
        rank = np.argsort(np.argsort(-score, axis=1), axis=1)
        drop = ticked & (rank >= k[start:start + 20000, None])
        sub[drop] = 0.0
        part[:, skill_idx] = sub
    return A


def line(name, model, sets):
    out = f"{name:<34}"
    for tag, (A, rows) in sets.items():
        p = model.predict_proba(pd.DataFrame(A, columns=cols))
        yt = y[rows]
        pred = model.classes_[p.argmax(1)]
        out += (f" | {tag}: {accuracy_score(yt, pred):.3f}/{f1_score(yt, pred, average='macro'):.3f}/"
                f"{top_k_accuracy_score(yt, p, k=3, labels=model.classes_):.3f}")
    print(out, flush=True)


full = {yr: X0.iloc[data.test_idx[yr]].to_numpy(dtype=np.float32) for yr in (2025, 2024)}
for yr in (2025, 2024):
    n = np.nansum(full[yr][:, skill_idx], axis=1)
    print(f"{yr} test rows: skills ticked per respondent: median {np.median(n):.0f}, "
          f"10th pct {np.percentile(n, 10):.0f}, 90th pct {np.percentile(n, 90):.0f}; "
          f"share with 8 or fewer {np.mean(n <= 8):.2f}")

tests = {}
for mode in ("random", "popular"):
    for k in (3, 5, 8, 12):
        tests[(mode, k)] = {f"{yr % 100}": (thin(full[yr], k, mode), data.test_idx[yr]) for yr in (2025, 2024)}
tests[("full", 0)] = {f"{yr % 100}": (full[yr], data.test_idx[yr]) for yr in (2025, 2024)}
majority = {yr: float((y[data.test_idx[yr]] == "Web Developer").mean()) for yr in (2025, 2024)}
print("majority baseline:", majority, " (cells are acc/macroF1/top3)")

shipped = joblib.load(os.path.join("models", "pathfinder_model.joblib"))["model"]   # the team's own artefact
print("\nSHIPPED MODEL")
for key, sets in tests.items():
    line(f"{key[0]} k<={key[1]}" if key[1] else "full profiles", shipped, sets)

# Train on the original rows plus one thinned copy each (random k from 3 to 15, half random, half popular).
t0 = time.time()
A = X0.iloc[tr].to_numpy(dtype=np.float32)
k = rng.integers(3, 16, size=len(A))
half = rng.random(len(A)) < 0.5
copy = np.where(half[:, None], thin(A, k, "random"), thin(A, k, "popular"))
Xa = pd.DataFrame(np.vstack([A, copy]), columns=cols)
ya = np.concatenate([y[tr], y[tr]])
wa = np.concatenate([train.row_weights(y[tr], year[tr], 1.0)] * 2)
aug = HistGradientBoostingClassifier(random_state=42).fit(Xa, ya, sample_weight=wa)
print(f"\nTRAINED WITH THINNED COPIES ({len(Xa):,} rows, {time.time() - t0:.0f}s, {aug.n_iter_} rounds)")
for key, sets in tests.items():
    line(f"{key[0]} k<={key[1]}" if key[1] else "full profiles", aug, sets)
