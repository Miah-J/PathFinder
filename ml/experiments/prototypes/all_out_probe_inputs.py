# Prototype behind the evidence table in docs/superpowers/plans/2026-11-10-all-out-master-plan.md (10 Nov 2026).
# Run from ml/:  .venv/Scripts/python experiments/prototypes/all_out_probe_inputs.py   (run all_out_probe_base.py first: it
# builds the cached matrix the other two read). Exploratory: test rows were looked at once per variant.
"""Probe B: do new inputs or new targets move the numbers? Same rows, split and seed as the shipped model.

Exploratory only. Every variant is HGB with sqrt class weights (the shipped scheme), so each line compares directly
with the shipped model's 2025 row (0.726 / 0.4995 / 0.937) and 2024 row (0.783 / 0.615 / 0.974).
The cache read below is this session's own file, written by all_out_probe_base.py.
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

import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, log_loss, top_k_accuracy_score

import features as F
import train

data = pickle.load(open(os.path.join(SCRATCH, "pathfinder_all_out_probe.pkl"), "rb"))   # own cache from all_out_probe_base.py
X0, y, year = data.X, data.y, data.year
tr = data.train_rows
FILES = {2025: "survey_results_public.csv", 2024: "survey_2024.csv", 2023: "survey_2023.csv"}
WANT = ["LanguageWantToWorkWith", "DatabaseWantToWorkWith", "PlatformWantToWorkWith", "WebframeWantToWorkWith",
        "MiscTechWantToWorkWith"]
OTHER = ["EmbeddedHaveWorkedWith", "LearnCode", "CodingActivities", "ToolsTechWantToWorkWith"]

# Re-read the extra columns and line them up with the cached rows (same files, same filter, same order).
frames, asked = [], {}
for yr in sorted(FILES, reverse=True):
    head = pd.read_csv(FILES[yr], nrows=0).columns
    use = [c for c in ["DevType"] + WANT + OTHER if c in head]
    df = pd.read_csv(FILES[yr], usecols=use, low_memory=False)
    for c in WANT + OTHER:
        if c not in df.columns:
            df[c] = np.nan
    if yr <= 2024:   # mirror the fold of tools into platforms
        df["PlatformWantToWorkWith"] = (df["PlatformWantToWorkWith"].fillna("") + ";" +
                                        df["ToolsTechWantToWorkWith"].fillna("")).str.strip(";")
    asked[yr] = {c: {o for a in df[c] for o in F._split_options(a)} for c in WANT + OTHER}
    df["family"] = df["DevType"].map(F.role_mapper(yr))
    df = df[df["family"].notna()].reset_index(drop=True)
    df["year"] = yr
    frames.append(df)
extra = pd.concat(frames, ignore_index=True)
assert (extra["family"].to_numpy() == y).all() and (extra["year"].to_numpy() == year).all(), "rows not aligned"


def multihot(col, min_pos=50):
    spelling = {}
    for yr in sorted(asked, reverse=True):
        for o in sorted(asked[yr][col]):
            spelling.setdefault(F._option_key(o), o.strip())
    keys = sorted(spelling)
    pos = {k: j for j, k in enumerate(keys)}
    block = np.zeros((len(extra), len(keys)), dtype=np.float32)
    for r, a in enumerate(extra[col].tolist()):
        for o in F._split_options(a):
            block[r, pos[F._option_key(o)]] = 1.0
    for yr in asked:
        offered = {F._option_key(o) for o in asked[yr][col]}
        block[np.ix_(year == yr, [j for k, j in pos.items() if k not in offered])] = np.nan
    out = pd.DataFrame(block, columns=[f"{col}_{spelling[k]}" for k in keys])
    return out[[c for c in out.columns if out[c].sum() >= min_pos]]


def counts(X):
    """How many options a row ticked per question, NaN when its year did not ask the question at all."""
    out = {}
    for q in F.QUESTION_COLS:
        cols = [c for c in X.columns if c.startswith(q + "_")]
        block = X[cols]
        n = block.sum(axis=1, min_count=1)
        out[f"n_{q}"] = n
    out = pd.DataFrame(out)
    out["n_all"] = out.sum(axis=1)
    return out.astype(np.float32)


yrs = X0["YearsCode"].to_numpy()


def score(name, model, X, labels_to_family=None):
    line = f"{name:<46}"
    for yr in (2025, 2024):
        rows = data.test_idx[yr]
        p = model.predict_proba(X.iloc[rows])
        classes = model.classes_
        if labels_to_family is not None:      # sum role probabilities into families
            fams = sorted(set(labels_to_family.values()))
            p = np.stack([p[:, [i for i, c in enumerate(classes) if labels_to_family[c] == f]].sum(1) for f in fams], 1)
            classes = np.array(fams)
        yt = y[rows]
        pred = classes[p.argmax(1)]
        j = yrs[rows] <= 2
        line += (f" | {yr}: acc {accuracy_score(yt, pred):.4f} mF1 {f1_score(yt, pred, average='macro'):.4f} "
                 f"top3 {top_k_accuracy_score(yt, p, k=3, labels=classes):.4f} ll {log_loss(yt, p, labels=classes):.3f} "
                 f"0-2y {accuracy_score(yt[j], pred[j]):.3f}/{top_k_accuracy_score(yt[j], p[j], k=3, labels=classes):.3f}")
    print(line, flush=True)


def fit(X, target=y):
    t0 = time.time()
    m = HistGradientBoostingClassifier(random_state=42).fit(
        X.iloc[tr], target[tr], sample_weight=train.row_weights(target[tr], year[tr], 1.0))
    return m, time.time() - t0


m, secs = fit(X0)
print(f"(one fit takes {secs:.0f}s)")
score("base (shipped recipe, refit)", m, X0)

want = pd.concat([multihot(c) for c in WANT], axis=1)
emb = multihot("EmbeddedHaveWorkedWith")
learn = pd.concat([multihot("LearnCode"), multihot("CodingActivities")], axis=1)
cnt = counts(X0)
print(f"want {want.shape[1]} cols, embedded {emb.shape[1]}, learn/activities {learn.shape[1]}, counts {cnt.shape[1]}")

variants = {
    "+ counts per question": pd.concat([X0, cnt], axis=1),
    "+ want to work with": pd.concat([X0, want], axis=1),
    "+ embedded (2024 only)": pd.concat([X0, emb], axis=1),
    "+ learn code, coding activities": pd.concat([X0, learn], axis=1),
    "+ want + counts + embedded": pd.concat([X0, want, cnt, emb], axis=1),
}
for name, X in variants.items():
    m, _ = fit(X)
    score(name, m, X)

# Fine roles as the training target, summed back into families.
def role_key(devtype):
    s = devtype.split(";")[0].strip().lower()
    for key, words in [("full-stack", ["full-stack"]), ("front-end", ["front-end"]), ("back-end", ["back-end"]),
                       ("mobile", ["mobile"]), ("game", ["game", "graphics"]), ("embedded", ["embedded"]),
                       ("desktop", ["desktop"]), ("hardware", ["hardware"]), ("sre", ["site reliability"]),
                       ("sysadmin", ["system administrator"]), ("cloud", ["cloud"]), ("devops", ["devops"]),
                       ("data engineer", ["data engineer", "engineer, data"]), ("analyst", ["analyst"]),
                       ("ml/ds", ["data scientist", "machine learning", "ai/ml"])]:
        if any(w in s for w in words):
            return key
    return "other"


roles = []
for yr in sorted(FILES, reverse=True):
    d = pd.read_csv(FILES[yr], usecols=["DevType"], low_memory=False)["DevType"]
    d = d[d.map(F.role_mapper(yr)).notna()]
    roles.append(d.map(role_key))
role = pd.concat(roles, ignore_index=True).to_numpy()
print(pd.Series(role).value_counts().to_dict())
to_family = {r: pd.Series(y[role == r]).mode()[0] for r in set(role)}
assert all((y[role == r] == f).all() for r, f in to_family.items() if r != "other"), "a role spans two families"
m, _ = fit(X0, target=role)
score("fine roles -> summed to families", m, X0, labels_to_family=to_family)
rows = data.test_idx[2025]
p = m.predict_proba(X0.iloc[rows])
print(f"role-level 2025: top1 {accuracy_score(role[rows], m.classes_[p.argmax(1)]):.3f} "
      f"top3 {top_k_accuracy_score(role[rows], p, k=3, labels=m.classes_):.3f} "
      f"majority {pd.Series(role[rows]).value_counts(normalize=True).iloc[0]:.3f} ({len(m.classes_)} roles)")
both = pd.concat([X0, want, cnt, emb], axis=1)
m, _ = fit(both, target=role)
score("fine roles + want + counts + embedded", m, both, labels_to_family=to_family)
