# Prototype behind the D1 tables in docs/superpowers/plans/2026-10-13-accuracy-remote-model-and-study-data.md
# (13 Oct 2026). Run from ml/:  .venv/Scripts/python experiments/prototypes/accuracy_levers.py
"""Which levers actually improve accuracy? Same split/seed/model as train.py; one change at a time."""
import os, re, sys
sys.path.insert(0, os.getcwd()); sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, top_k_accuracy_score
from sklearn.model_selection import train_test_split
from features import SKILL_COLS, YEARS_COL, build_matrix, to_family
from train import sqrt_weights, SEED

df = pd.read_csv("survey_results_public.csv", low_memory=False)
df["family"] = df["DevType"].map(to_family)
data = df[df["family"].notna()].reset_index(drop=True)
y = data["family"].to_numpy()
tr, te = train_test_split(np.arange(len(data)), test_size=0.2, stratify=y, random_state=SEED)
years = data[YEARS_COL].to_numpy()
junior_te = years[te] <= 2

def multihot(col):
    d = data[col].fillna("").astype(str).str.get_dummies(sep=";")
    return d.loc[:, [c for c in d.columns if c.strip()]].add_prefix(col + "_").astype(np.float32)

base, _ = build_matrix(data)
def prune(X): return X[[c for c in X.columns if c == YEARS_COL or X[c].sum() >= 50]]
X0 = prune(base)

from catalog import app_catalog  # the app's 45-option catalog at commit 206852e
_cats, _ = app_catalog()
app_opts = {f"{c}_{i}" for c, items in _cats.items() for i in items}
def restrict(X):  # what the app can actually send: catalog skills only, other skill columns forced to 0
    X = X.copy()
    hide = [c for c in X.columns if any(c.startswith(s + "_") for s in SKILL_COLS) and c not in app_opts]
    X[hide] = 0.0
    return X

def run(name, X, weights=None, params=None, test_X=None):
    m = HistGradientBoostingClassifier(random_state=SEED, **(params or {}))
    w = sqrt_weights(y[tr]) if weights is None else weights
    m.fit(X.iloc[tr], y[tr], sample_weight=w)
    Xt = X.iloc[te] if test_X is None else test_X.iloc[te]
    p = m.predict_proba(Xt); pred = m.classes_[p.argmax(1)]
    acc = accuracy_score(y[te], pred); f1 = f1_score(y[te], pred, average="macro")
    t3 = top_k_accuracy_score(y[te], p, k=3, labels=m.classes_)
    jacc = accuracy_score(y[te][junior_te], pred[junior_te])
    jt3 = top_k_accuracy_score(y[te][junior_te], p[junior_te], k=3, labels=m.classes_)
    pcf = dict(zip(m.classes_, f1_score(y[te], pred, average=None, labels=m.classes_)))
    print(f"{name:<52} acc {acc:.3f}  macroF1 {f1:.3f}  top3 {t3:.3f} | 0-2yrs acc {jacc:.3f} top3 {jt3:.3f} | "
          f"F1 game {pcf['Game/Graphics']:.2f} devops {pcf['DevOps/Cloud']:.2f} mobile {pcf['Mobile Developer']:.2f} data {pcf['Data/AI']:.2f}  [{X.shape[1]} feats]", flush=True)
    return m

print(f"App catalog: {len(app_opts)} skill options; model uses {sum(c != YEARS_COL and not c.startswith('EdLevel') for c in X0.columns)}\n")
print("A. WHAT THE APP CAN SEND")
run("A1 current model, full survey inputs (reported)", X0)
run("A2 current model, inputs limited to app catalog", X0, test_X=restrict(X0))
run("A3 retrained on app-catalog features only", restrict(X0))

print("\nB. ADD ONE MORE SURVEY QUESTION (on top of full 4 columns)")
extras = {c: prune(multihot(c)) for c in ["DevEnvsHaveWorkedWith", "OpSysProfessional use", "SOTagsHaveWorkedWith",
                                          "AIModelsHaveWorkedWith", "OfficeStackAsyncHaveWorkedWith"]}
for c, E in extras.items():
    run(f"B +{c}", pd.concat([X0, E], axis=1))
best2 = pd.concat([X0, extras["DevEnvsHaveWorkedWith"], extras["OpSysProfessional use"]], axis=1)
run("B +DevEnvs +OpSysProfessional", best2)

print("\nC. TRAINING CHANGES (full 4 columns)")
run("C1 tuned HGB (lr .05, 600 iters, l2 1.0, leaf 20)", X0,
    params=dict(learning_rate=0.05, max_iter=600, l2_regularization=1.0, min_samples_leaf=20, early_stopping=True))
w = sqrt_weights(y[tr]) * np.where(years[tr] <= 5, 3.0, 1.0)
run("C2 juniors (<=5 yrs) weighted x3", X0, weights=w)
ml = data["MainBranch"].fillna("")
mb = pd.get_dummies(ml, prefix="MainBranch").astype(np.float32)
run("C3 +MainBranch (pro/learner/hobbyist)", pd.concat([X0, mb], axis=1))
