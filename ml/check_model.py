"""Independent checks on pathfinder_model.joblib: re-score, fair baselines, shuffled-label control, bootstrap CI,
5-fold CV, and whether the app's match % can be read literally. Run after train.py:  python check_model.py
(Loads the joblib bundle that train.py wrote locally – only load bundles you trained yourself.)"""
import os, sys, hashlib
sys.path.insert(0, os.getcwd())
import joblib, numpy as np, pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, top_k_accuracy_score
from sklearn.model_selection import StratifiedKFold, train_test_split
from features import build_matrix, to_family, YEARS_COL
from train import sqrt_weights, MIN_POSITIVES, SEED

b = joblib.load("pathfinder_model.joblib")
m = b["model"]
print("1. WHAT IS SAVED")
print(f"   {type(m).__name__}, {m.n_iter_} boosting rounds x {len(m.classes_)} classes, {m.n_features_in_} input features")
print(f"   trained on {b['meta']['train_rows']:,} rows of a CSV with sha256 {b['meta']['csv_sha256'][:12]}…")

df = pd.read_csv("survey_results_public.csv", low_memory=False)
df["family"] = df["DevType"].map(to_family)
data = df[df["family"].notna()]
X, _ = build_matrix(data)
X = X[[c for c in X.columns if c == YEARS_COL or X[c].sum() >= MIN_POSITIVES]]
assert list(X.columns) == b["columns"], "feature columns differ from the saved model"
y = data["family"].to_numpy()
tr, te = train_test_split(np.arange(len(X)), test_size=0.2, stratify=y, random_state=SEED)
Xte, yte = X.iloc[te], y[te]
p = m.predict_proba(Xte); pred = m.classes_[p.argmax(1)]
acc, f1, t3 = accuracy_score(yte, pred), f1_score(yte, pred, average="macro"), top_k_accuracy_score(yte, p, k=3, labels=m.classes_)
print(f"\n2. SAVED MODEL RE-SCORED on its 6,032 unseen test rows: acc {acc:.3f}  macro F1 {f1:.3f}  top-3 {t3:.3f}")
leak = [c for c in X.columns if c.lower().startswith(("devtype", "family", "country", "age"))]
print(f"   features derived from the answer / Country / Age: {leak or 'none'}")

print("\n3. FAIR BASELINES (same test rows)")
order = pd.Series(y[tr]).value_counts().index.tolist()
maj = np.full(len(yte), order[0])
print(f"   always say '{order[0]}':        acc {accuracy_score(yte, maj):.3f}  macro F1 {f1_score(yte, maj, average='macro'):.3f}")
print(f"   always list 3 biggest families: top-3 {np.isin(yte, order[:3]).mean():.3f}  ({', '.join(order[:3])})")

print("\n4. SHUFFLED-LABEL CONTROL (same pipeline, answers scrambled -> any real model must beat this)")
rng = np.random.default_rng(0)
ys = rng.permutation(y[tr])
c = HistGradientBoostingClassifier(random_state=SEED).fit(X.iloc[tr], ys, sample_weight=sqrt_weights(ys))
pc = c.predict_proba(Xte); pcd = c.classes_[pc.argmax(1)]
print(f"   acc {accuracy_score(yte, pcd):.3f}  macro F1 {f1_score(yte, pcd, average='macro'):.3f}  top-3 {top_k_accuracy_score(yte, pc, k=3, labels=c.classes_):.3f}")

print("\n5. HOW SURE ARE THE NUMBERS")
boot = {"acc": [], "f1": [], "t3": []}
hit3 = (np.argsort(-p, axis=1)[:, :3] == np.searchsorted(m.classes_, yte)[:, None]).any(1)
for _ in range(1000):
    i = rng.integers(0, len(yte), len(yte))
    boot["acc"].append((pred[i] == yte[i]).mean()); boot["t3"].append(hit3[i].mean())
    boot["f1"].append(f1_score(yte[i], pred[i], average="macro"))
for k, name in [("acc", "accuracy"), ("f1", "macro F1"), ("t3", "top-3")]:
    lo, hi = np.percentile(boot[k], [2.5, 97.5]); print(f"   95% bootstrap interval, {name:<8}: {lo:.3f} – {hi:.3f}")
cv = {"acc": [], "f1": [], "t3": []}
for ftr, fte in StratifiedKFold(5, shuffle=True, random_state=SEED).split(X, y):
    f = HistGradientBoostingClassifier(random_state=SEED).fit(X.iloc[ftr], y[ftr], sample_weight=sqrt_weights(y[ftr]))
    fp = f.predict_proba(X.iloc[fte]); fpd = f.classes_[fp.argmax(1)]
    cv["acc"].append(accuracy_score(y[fte], fpd)); cv["f1"].append(f1_score(y[fte], fpd, average="macro"))
    cv["t3"].append(top_k_accuracy_score(y[fte], fp, k=3, labels=f.classes_))
print("   5-fold cross-validation: " + "  ".join(f"{n} {np.mean(v):.3f} ± {np.std(v):.3f}" for n, v in
                                                 [("acc", cv["acc"]), ("macro F1", cv["f1"]), ("top-3", cv["t3"])]))

print("\n6. CAN THE APP'S 'MATCH %' BE READ LITERALLY? (top family's score vs how often it is right)")
top = p.max(1); right = pred == yte
for lo, hi in [(0, .4), (.4, .6), (.6, .8), (.8, .9), (.9, 1.01)]:
    s = (top >= lo) & (top < hi)
    if s.sum(): print(f"   app shows {int(lo*100):>2}–{min(int(hi*100),100)}%: n={s.sum():>5}  right {right[s].mean():.0%}  (avg score {top[s].mean():.0%})")
