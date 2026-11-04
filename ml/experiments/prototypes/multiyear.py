# Prototype behind the D1 tables in docs/superpowers/plans/2026-10-13-accuracy-remote-model-and-study-data.md
# (13 Oct 2026). Run from ml/:  .venv/Scripts/python experiments/prototypes/multiyear.py
"""Does adding the 2023/2024 surveys improve predictions on 2025 respondents? Same 2025 test rows throughout."""
import os, sys
sys.path.insert(0, os.getcwd())
import numpy as np, pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, top_k_accuracy_score
from sklearn.model_selection import train_test_split
from features import SKILL_COLS, EDU_COL, YEARS_COL, build_matrix, to_family
from train import sqrt_weights, SEED

def family(d):  # 2024's "Developer, AI" is the predecessor of the excluded 2025 "AI apps or physical AI"
    return None if isinstance(d, str) and d.strip().lower() == "developer, ai" else to_family(d)

y25 = pd.read_csv("survey_results_public.csv", low_memory=False)
y25["family"] = y25["DevType"].map(family)
d25 = y25[y25["family"].notna()].reset_index(drop=True)
vocab = {c: set(d25[c].dropna().str.split(";").explode().str.strip()) for c in SKILL_COLS}
canon = {c: {o.lower(): o for o in vocab[c]} for c in SKILL_COLS}

def harmonise(path, year):
    df = pd.read_csv(path, low_memory=False)
    df["family"] = df["DevType"].map(family)
    df = df[df["family"].notna()].copy()
    # 2025 folded "tools" (Docker, npm, Kubernetes…) into the platform question.
    df["PlatformHaveWorkedWith"] = (df["PlatformHaveWorkedWith"].fillna("") + ";" + df["ToolsTechHaveWorkedWith"].fillna("")).str.strip(";")
    lost = {}
    for c in SKILL_COLS:
        opts = df[c].fillna("").str.split(";")
        def fix(lst):
            out = []
            for o in lst:
                o = o.strip()
                if not o: continue
                k = o.lower().replace("ibm cloud or watson", "ibm cloud")
                if k in canon[c]: out.append(canon[c][k])
                else: lost[f"{c}:{o}"] = lost.get(f"{c}:{o}", 0) + 1
            return ";".join(out)
        df[c] = opts.map(fix)
    df[EDU_COL] = df[EDU_COL].replace({"Something else": "Other (please specify):"})
    big = sorted(((n, k) for k, n in lost.items() if n >= 300), reverse=True)[:12]
    print(f"{year}: {len(df):,} usable rows | options not in 2025 vocab (n>=300): {[f'{k} ({n})' for n, k in big]}")
    print("   families:", df["family"].value_counts().to_dict())
    return df.reset_index(drop=True)

d24 = harmonise("survey_2024.csv", 2024)
d23 = harmonise("survey_2023.csv", 2023)

X25, med = build_matrix(d25)
cols = [c for c in X25.columns if c == YEARS_COL or X25[c].sum() >= 50]
X25 = X25[cols]
y = d25["family"].to_numpy()
tr, te = train_test_split(np.arange(len(d25)), test_size=0.2, stratify=y, random_state=SEED)
Xte, yte = X25.iloc[te], y[te]
junior = Xte[YEARS_COL].to_numpy() <= 2
X24 = build_matrix(d24, columns=cols, years_median=med)[0]
X23 = build_matrix(d23, columns=cols, years_median=med)[0]

def run(name, extras, older_weight=1.0):
    Xs = [X25.iloc[tr]] + [e[0] for e in extras]
    ys = [y[tr]] + [e[1]["family"].to_numpy() for e in extras]
    Xtr, ytr = pd.concat(Xs, ignore_index=True), np.concatenate(ys)
    w = sqrt_weights(ytr) * np.concatenate([np.ones(len(tr))] + [np.full(len(e[0]), older_weight) for e in extras])
    m = HistGradientBoostingClassifier(random_state=SEED).fit(Xtr, ytr, sample_weight=w)
    p = m.predict_proba(Xte); pred = m.classes_[p.argmax(1)]
    f1s = dict(zip(m.classes_, f1_score(yte, pred, average=None, labels=m.classes_)))
    print(f"{name:<34} train {len(ytr):>6,} | acc {accuracy_score(yte, pred):.3f} macroF1 {f1_score(yte, pred, average='macro'):.3f} "
          f"top3 {top_k_accuracy_score(yte, p, k=3, labels=m.classes_):.3f} | 0-2y acc {accuracy_score(yte[junior], pred[junior]):.3f} "
          f"top3 {top_k_accuracy_score(yte[junior], p[junior], k=3, labels=m.classes_):.3f} | F1 " +
          " ".join(f"{k.split('/')[0].split(' ')[0][:6]} {v:.2f}" for k, v in f1s.items()), flush=True)

print(f"\nEvaluated on the same {len(te):,} 2025 test rows ({junior.sum()} with 0-2 yrs)\n")
run("2025 only (current)", [])
run("2025 + 2024", [(X24, d24)])
run("2025 + 2023", [(X23, d23)])
run("2025 + 2024 + 2023", [(X24, d24), (X23, d23)])
run("2025 + 2024 + 2023, older x0.5", [(X24, d24), (X23, d23)], older_weight=0.5)
