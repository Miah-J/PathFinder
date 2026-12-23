# Prototype behind the evidence table in docs/superpowers/plans/2026-11-10-all-out-master-plan.md (10 Nov 2026).
# Run from ml/:  .venv/Scripts/python experiments/prototypes/all_out_probe_base.py   (run all_out_probe_base.py first: it
# builds the cached matrix the other two read). Exploratory: test rows were looked at once per variant.
"""Probe A: reproduce the shipped model, test post-hoc logit adjustment, and check on-device parity.

Exploratory only: numbers here pick nothing; the plan re-runs anything it adopts under a proper validation protocol.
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
from sklearn.metrics import accuracy_score, f1_score, log_loss, top_k_accuracy_score

import train

t0 = time.time()
cache = os.path.join(SCRATCH, "pathfinder_all_out_probe.pkl")
if os.path.exists(cache):
    data = pickle.load(open(cache, "rb"))
else:
    data = train.load_dataset("survey_results_public.csv", ["survey_2024.csv", "survey_2023.csv"], "all", verbose=False)
    pickle.dump(data, open(cache, "wb"))
print(f"loaded in {time.time() - t0:.0f}s  X={data.X.shape}", flush=True)

X, y, year = data.X, data.y, data.year
tr = data.train_rows
classes = np.array(sorted(set(y)))


def report(name, proba, rows, labels=classes):
    yt = y[rows]
    pred = labels[proba.argmax(1)]
    yrs = X["YearsCode"].to_numpy()[rows]
    junior = yrs <= 2
    out = (f"{name:<44} acc {accuracy_score(yt, pred):.4f}  mF1 {f1_score(yt, pred, average='macro'):.4f}  "
           f"top3 {top_k_accuracy_score(yt, proba, k=3, labels=labels):.4f}  "
           f"ll {log_loss(yt, proba, labels=labels):.4f}  "
           f"| 0-2y n={junior.sum()} acc {accuracy_score(yt[junior], pred[junior]):.3f} "
           f"top3 {top_k_accuracy_score(yt[junior], proba[junior], k=3, labels=labels):.3f}")
    print(out, flush=True)


# 1. The shipped bundle, scored again.
bundle = joblib.load(os.path.join("models", "pathfinder_model.joblib"))
shipped = bundle["model"]
assert list(bundle["columns"]) == list(X.columns), "column mismatch with the shipped bundle"
for yr in (2025, 2024):
    rows = data.test_idx[yr]
    report(f"shipped sqrt-weights [{yr}]", shipped.predict_proba(X.iloc[rows]), rows, shipped.classes_)

# 2. Unweighted HGB, then post-hoc logit adjustment: p_tau ~ p * prior^(-tau).
t0 = time.time()
plain = HistGradientBoostingClassifier(random_state=42).fit(X.iloc[tr], y[tr])
print(f"unweighted fit {time.time() - t0:.0f}s, {plain.n_iter_} rounds", flush=True)
prior = pd.Series(y[tr]).value_counts(normalize=True).reindex(plain.classes_).to_numpy()
print("train prior:", dict(zip(plain.classes_, prior.round(4))))
for yr in (2025, 2024):
    rows = data.test_idx[yr]
    p = plain.predict_proba(X.iloc[rows])
    for tau in (0.0, 0.15, 0.25, 0.35, 0.5, 0.65, 0.8, 1.0):
        q = p * prior ** (-tau)
        q /= q.sum(1, keepdims=True)
        report(f"unweighted + logit adj tau={tau:<4} [{yr}]", q, rows, plain.classes_)

# 3. On-device parity: evaluate the shipped trees with plain array code and compare with predict_proba.
predictors = shipped._predictors              # [iteration][class] -> TreePredictor
baseline = np.asarray(shipped._baseline_prediction).reshape(-1)
n_nodes = sum(len(t.nodes) for it in predictors for t in it)
depth = max(int(t.nodes["depth"].max()) for it in predictors for t in it)
cat = any(bool(t.nodes["is_categorical"].any()) for it in predictors for t in it)
print(f"trees: {len(predictors)} rounds x {len(predictors[0])} classes = {len(predictors) * len(predictors[0])}, "
      f"nodes {n_nodes}, max depth {depth}, categorical splits {cat}, baseline {baseline.round(4)}")
thresholds = np.concatenate([t.nodes["num_threshold"][t.nodes["is_leaf"] == 0] for it in predictors for t in it])
print("thresholds exactly representable as float32:", bool(np.all(thresholds == thresholds.astype(np.float32))),
      " distinct:", len(np.unique(thresholds)))


def tree_values(nodes, A):
    idx = np.zeros(len(A), dtype=np.int64)
    for _ in range(64):
        leaf = nodes["is_leaf"][idx].astype(bool)
        if leaf.all():
            break
        f = nodes["feature_idx"][idx]
        v = A[np.arange(len(A)), f]
        left = np.where(np.isnan(v), nodes["missing_go_to_left"][idx].astype(bool), v <= nodes["num_threshold"][idx])
        nxt = np.where(left, nodes["left"][idx], nodes["right"][idx])
        idx = np.where(leaf, idx, nxt)
    return nodes["value"][idx]


def plain_proba(A):
    raw = np.tile(baseline, (len(A), 1)).astype(np.float64)
    for it in predictors:
        for k, t in enumerate(it):
            raw[:, k] += tree_values(t.nodes, A)
    raw -= raw.max(1, keepdims=True)
    e = np.exp(raw)
    return e / e.sum(1, keepdims=True)


rng = np.random.default_rng(0)
rows = np.concatenate([data.test_idx[2025], data.test_idx[2024]])
A = X.iloc[rows].to_numpy(dtype=np.float64)
d1 = np.abs(plain_proba(A) - shipped.predict_proba(X.iloc[rows])).max()
# App-shaped requests: every option asked (0/1, never NaN), 3..40 picks, one education column, whole years.
cols = list(X.columns)
skill = [i for i, c in enumerate(cols) if train.split_column(c)]
edu = [i for i, c in enumerate(cols) if c.startswith("EdLevel_")]
B = np.zeros((10000, len(cols)))
for r in range(len(B)):
    B[r, rng.choice(skill, size=rng.integers(3, 41), replace=False)] = 1
    B[r, rng.choice(edu)] = 1
    B[r, cols.index("YearsCode")] = rng.integers(0, 51)
d2 = np.abs(plain_proba(B) - shipped.predict_proba(pd.DataFrame(B, columns=cols))).max()
print(f"parity max |dp|: test rows {d1:.2e}, 10,000 app-shaped rows {d2:.2e}")
t0 = time.time()
plain_proba(B[:1])
print(f"one prediction in numpy (not optimised): {1000 * (time.time() - t0):.1f} ms; "
      f"float32 file estimate {n_nodes * 14 / 1024:.0f} KB")
