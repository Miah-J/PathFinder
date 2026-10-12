"""Train the PathFinder career-family classifier on the Stack Overflow 2025 survey.

Usage:
    python train.py --csv survey_results_public.csv --out pathfinder_model.joblib

Prints a full report (baselines, three models, imbalance handling, per-class F1, experience bands, Kenya slice)
and saves the chosen model bundle for serve.py. Also writes metrics.json for the report.
"""
import argparse
import json

import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier, RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix, f1_score, top_k_accuracy_score
from sklearn.model_selection import train_test_split

from features import EDU_COL, SKILL_COLS, TARGET_COL, YEARS_COL, build_matrix, to_family

MIN_POSITIVES = 50
SEED = 42


def sqrt_weights(y):
    counts = pd.Series(y).value_counts()
    k = len(counts)
    return pd.Series(y).map(lambda v: np.sqrt(len(y) / (k * counts[v]))).to_numpy()


def evaluate(name, model, X_test, y_test, results):
    proba = model.predict_proba(X_test)
    pred = model.classes_[proba.argmax(axis=1)]
    row = {
        "model": name,
        "accuracy": round(accuracy_score(y_test, pred), 4),
        "macro_f1": round(f1_score(y_test, pred, average="macro"), 4),
        "top3": round(top_k_accuracy_score(y_test, proba, k=3, labels=model.classes_), 4),
        "top5": round(top_k_accuracy_score(y_test, proba, k=5, labels=model.classes_), 4),
    }
    results.append(row)
    print(f"{name:<38} acc {row['accuracy']:.3f}  macroF1 {row['macro_f1']:.3f}  top3 {row['top3']:.3f}  top5 {row['top5']:.3f}")
    return pred, proba


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--csv", required=True)
    ap.add_argument("--out", default="pathfinder_model.joblib")
    args = ap.parse_args()

    df = pd.read_csv(args.csv, low_memory=False)
    print(f"Loaded {df.shape[0]:,} rows x {df.shape[1]} columns")
    for col in SKILL_COLS + [EDU_COL, YEARS_COL, TARGET_COL]:
        if col not in df.columns:
            raise SystemExit(f"Missing column {col!r}. Check the survey year's column names.")

    df["family"] = df[TARGET_COL].map(to_family)
    unmapped = df.loc[df["family"].isna(), TARGET_COL].fillna("<blank>").value_counts()
    print("\nDevType values NOT used (review this list):")
    print(unmapped.to_string())
    data = df[df["family"].notna()].copy()
    print(f"\nUsable rows: {len(data):,}")
    print(data["family"].value_counts().to_string())

    X, years_median = build_matrix(data)
    keep = [c for c in X.columns if c == YEARS_COL or X[c].sum() >= MIN_POSITIVES]
    X = X[keep]
    y = data["family"].to_numpy()
    print(f"\nFeatures: {X.shape[1]}")

    idx = np.arange(len(X))
    tr, te = train_test_split(idx, test_size=0.2, stratify=y, random_state=SEED)
    X_train, X_test, y_train, y_test = X.iloc[tr], X.iloc[te], y[tr], y[te]

    majority = pd.Series(y_train).value_counts().idxmax()
    base_acc = float((y_test == majority).mean())
    print(f"\nMajority baseline ({majority}): {base_acc:.3f}   Random guess: {1 / len(set(y)):.3f}\n")

    results = []
    lr = LogisticRegression(max_iter=2000)
    lr.fit(X_train, y_train)
    evaluate("Logistic Regression", lr, X_test, y_test, results)

    rf = RandomForestClassifier(n_estimators=300, min_samples_leaf=2, n_jobs=-1, random_state=SEED)
    rf.fit(X_train, y_train)
    evaluate("Random Forest", rf, X_test, y_test, results)

    hgb_plain = HistGradientBoostingClassifier(random_state=SEED)
    hgb_plain.fit(X_train, y_train)
    evaluate("HistGradientBoosting (no weights)", hgb_plain, X_test, y_test, results)

    counts = pd.Series(y_train).value_counts()
    inv = pd.Series(y_train).map(lambda v: len(y_train) / (len(counts) * counts[v])).to_numpy()
    hgb_inv = HistGradientBoostingClassifier(random_state=SEED)
    hgb_inv.fit(X_train, y_train, sample_weight=inv)
    evaluate("HistGradientBoosting (inverse weights)", hgb_inv, X_test, y_test, results)

    model = HistGradientBoostingClassifier(random_state=SEED)
    model.fit(X_train, y_train, sample_weight=sqrt_weights(y_train))
    pred, proba = evaluate("HistGradientBoosting (sqrt weights) *", model, X_test, y_test, results)

    print("\nPer-class report (chosen model):")
    print(classification_report(y_test, pred, digits=3))
    print("Confusion matrix (rows = true, cols = predicted):")
    print(pd.DataFrame(confusion_matrix(y_test, pred, labels=model.classes_),
                       index=model.classes_, columns=model.classes_).to_string())

    # Accuracy by experience band – the key limitation for students.
    years = X_test[YEARS_COL].to_numpy()
    bands = pd.cut(years, bins=[-1, 2, 5, 10, 100], labels=["0-2", "3-5", "6-10", "11+"])
    band_rows = []
    print("\nBy years coding:")
    for band in ["0-2", "3-5", "6-10", "11+"]:
        m = np.asarray(bands == band)
        if m.sum() == 0:
            continue
        acc = accuracy_score(y_test[m], pred[m])
        t3 = top_k_accuracy_score(y_test[m], proba[m], k=3, labels=model.classes_)
        band_rows.append({"band": band, "n": int(m.sum()), "accuracy": round(acc, 4), "top3": round(t3, 4)})
        print(f"  {band:>5} yrs  n={m.sum():>5}  acc {acc:.3f}  top3 {t3:.3f}")

    # Kenya slice (evidence for the gap sentence). Small n – report with care.
    kenya = {}
    if "Country" in data.columns:
        km = (data["Country"].iloc[te] == "Kenya").to_numpy()
        if km.sum() > 0:
            kenya = {
                "n": int(km.sum()),
                "accuracy": round(accuracy_score(y_test[km], pred[km]), 4),
                "top3": round(top_k_accuracy_score(y_test[km], proba[km], k=3, labels=model.classes_), 4),
            }
            print(f"\nKenya test respondents: {kenya}")

    # Per-family skill lift, used to explain "why" in the app.
    skill_cols = [c for c in X.columns if any(c.startswith(s + "_") for s in SKILL_COLS)]
    lift = X_train[skill_cols].groupby(y_train).mean() - X_train[skill_cols].mean()

    bundle = {
        "model": model,
        "columns": list(X.columns),
        "classes": list(model.classes_),
        "years_median": years_median,
        "lift": lift,
        "skill_cols": SKILL_COLS,
        "meta": {"rows": int(len(X)), "features": int(X.shape[1]), "seed": SEED, "baseline": base_acc},
    }
    joblib.dump(bundle, args.out)
    with open("metrics.json", "w") as f:
        json.dump({"baseline": base_acc, "models": results, "bands": band_rows, "kenya": kenya}, f, indent=2)
    print(f"\nSaved {args.out} and metrics.json")


if __name__ == "__main__":
    main()
