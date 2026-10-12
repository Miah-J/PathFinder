# Prototype behind the D1 tables in docs/superpowers/plans/2026-10-13-accuracy-remote-model-and-study-data.md
# (13 Oct 2026). Run from ml/:  .venv/Scripts/python experiments/prototypes/union_vocab.py
"""Use the questions 2025 dropped (game engines in ToolsTech, libraries in MiscTech) by training on 2023-2025 with
'not asked that year' = missing (NaN), which HistGradientBoosting handles natively.
Two test sets: the usual 2025 test rows, and held-out 2024 rows (which DO have engine/library answers – closest to
an app that asks every question)."""
import os, sys
sys.path.insert(0, os.getcwd())
import numpy as np, pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, top_k_accuracy_score
from sklearn.model_selection import train_test_split
from features import SKILL_COLS, EDU_COL, YEARS_COL, to_family, years_numeric
from train import sqrt_weights, SEED

def family(d):
    return None if isinstance(d, str) and d.strip().lower() == "developer, ai" else to_family(d)

COLS = SKILL_COLS + ["MiscTechHaveWorkedWith"]
def load(path, year):
    df = pd.read_csv(path, low_memory=False)
    if "ToolsTechHaveWorkedWith" in df:   # 2023/2024: tools were a separate question; 2025 folds them into platforms
        df["PlatformHaveWorkedWith"] = (df["PlatformHaveWorkedWith"].fillna("") + ";" + df["ToolsTechHaveWorkedWith"].fillna("")).str.strip(";")
    if "MiscTechHaveWorkedWith" not in df: df["MiscTechHaveWorkedWith"] = np.nan
    df[EDU_COL] = df[EDU_COL].replace({"Something else": "Other (please specify):"})
    asked = {c: set(df[c].dropna().astype(str).str.split(";").explode().str.strip().str.lower().replace("ibm cloud or watson", "ibm cloud")) - {""} for c in COLS}
    df["family"] = df["DevType"].map(family)
    df = df[df["family"].notna()].reset_index(drop=True); df["year"] = year
    return df, asked

d25, a25 = load("survey_results_public.csv", 2025)
d24, a24 = load("survey_2024.csv", 2024)
d23, a23 = load("survey_2023.csv", 2023)
asked = {2025: a25, 2024: a24, 2023: a23}
allrows = pd.concat([d25, d24, d23], ignore_index=True)

parts = []
for c in COLS:
    lists = allrows[c].fillna("").str.split(";").map(lambda l: {o.strip().lower().replace("ibm cloud or watson", "ibm cloud") for o in l} - {""})
    vocab = sorted(set().union(*lists))
    counts = {o: 0 for o in vocab}
    for s in lists:
        for o in s: counts[o] += 1
    vocab = [o for o in vocab if counts[o] >= 50]
    M = np.zeros((len(allrows), len(vocab)), dtype=np.float32)
    idx = {o: i for i, o in enumerate(vocab)}
    for r, s in enumerate(lists):
        for o in s:
            if o in idx: M[r, idx[o]] = 1.0
    years = allrows["year"].to_numpy()
    for y, a in asked.items():           # option not offered that year -> unknown, not "no"
        rows = years == y
        for o, i in idx.items():
            if o not in a[c]: M[rows, i] = np.nan
    parts.append(pd.DataFrame(M, columns=[f"{c}_{o}" for o in vocab]))
edu = pd.get_dummies(allrows[EDU_COL].fillna("Unknown"), prefix=EDU_COL).astype(np.float32)
yrs = years_numeric(allrows[YEARS_COL]); yrs = yrs.fillna(yrs.median()).clip(0, 50).rename(YEARS_COL)
X = pd.concat(parts + [edu, yrs.to_frame().astype(np.float32)], axis=1)
y = allrows["family"].to_numpy(); year = allrows["year"].to_numpy()
new_only = [c for c in X.columns if X.loc[year == 2025, c].isna().all()]
print(f"Union features: {X.shape[1]} ({len(new_only)} not asked in 2025, e.g. "
      f"{[c.split('_',1)[1] for c in new_only if any(k in c.lower() for k in ('unity','unreal','godot','pandas','tensorflow','flutter','react native','numpy','torch'))][:10]})")

i25 = np.where(year == 2025)[0]; i24 = np.where(year == 2024)[0]; i23 = np.where(year == 2023)[0]
tr25, te25 = train_test_split(i25, test_size=0.2, stratify=y[i25], random_state=SEED)
tr24, te24 = train_test_split(i24, test_size=0.2, stratify=y[i24], random_state=SEED)
cols25 = [c for c in X.columns if c not in new_only]     # what a 2025-questions-only model can see

def evaluate(name, cols, train_idx, fill_missing_with_zero=False):
    Xc = X[cols].fillna(0.0) if fill_missing_with_zero else X[cols]
    m = HistGradientBoostingClassifier(random_state=SEED).fit(Xc.iloc[train_idx], y[train_idx], sample_weight=sqrt_weights(y[train_idx]))
    for tname, te in (("2025 test", te25), ("2024 test", te24)):
        p = m.predict_proba(Xc.iloc[te]); pred = m.classes_[p.argmax(1)]; yt = y[te]
        f1s = dict(zip(m.classes_, f1_score(yt, pred, average=None, labels=m.classes_)))
        jr = Xc.iloc[te][YEARS_COL].to_numpy() <= 2
        print(f"{name:<44} {tname}: acc {accuracy_score(yt, pred):.3f} macroF1 {f1_score(yt, pred, average='macro'):.3f} "
              f"top3 {top_k_accuracy_score(yt, p, k=3, labels=m.classes_):.3f} | 0-2y acc {accuracy_score(yt[jr], pred[jr]):.3f} (n={jr.sum()}) | "
              + " ".join(f"{k.split('/')[0].split(' ')[0][:6]} {v:.2f}" for k, v in f1s.items()), flush=True)

print()
evaluate("A 2025 only, 2025 questions", cols25, tr25, fill_missing_with_zero=True)
evaluate("B 2023-25, 2025 questions", cols25, np.concatenate([tr25, tr24, i23]), fill_missing_with_zero=True)
evaluate("C 2023-25, all questions (not asked = NaN)", list(X.columns), np.concatenate([tr25, tr24, i23]))
