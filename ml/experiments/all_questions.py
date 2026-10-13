"""Task A1: does training on several survey years and every question beat the 2025-only model?

Run from ml/ (a few minutes):
    .venv/Scripts/python experiments/all_questions.py                       # variants A, B, C1, C0.5 and the gate
    .venv/Scripts/python experiments/all_questions.py --with-2021-2022      # also variant D (needs survey_2021/2022.csv)

Variants (HistGradientBoosting + sqrt class weights, seed 42; "older" = every year before 2025):
    A     2025 only, 2025's questions                       the gate's reference: train.py's data and features
    B     2023-25, 2025's questions, older rows x0.5        the fallback if no all-questions variant passes the gate
    C1    2023-25, every question, older rows x1.0          a question a year did not ask is NaN, not 0
    C0.5  2023-25, every question, older rows x0.5
    D     the gate winner plus the 2021-22 rows             single-family respondents only; adopted only if it helps

A fills a blank YearsCode with the median of the usable 2025 rows, exactly as train.py does; the multi-year variants fill
with the median of all their training years (the model learns from pooled data, so it stores the pooled median).
Every year is split 80/20, stratified on family, seed 42. Test sets are the 2025 and 2024 test rows. 2023 (and 2021-22) have no
test set, so all their rows are training rows. The 2025 split reproduces train.py's test rows exactly (checked below).
The gate, set in the plan (D1): on the 2024 test rows macro F1 must be >= 0.02 above A, and on the 2025 test rows accuracy
must be at most 0.5 pt below A; if none passes, B ships. The plan does not say what to do when more than one passes: this
script's rule is that the one with the higher 2024 macro F1 wins.
"""
import argparse
import os
import sys
from dataclasses import dataclass

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))  # ml/, for features and train

import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, top_k_accuracy_score
from sklearn.model_selection import train_test_split

from features import (FAMILIES, TARGET_COL, YEARS_COL, build_all_questions_matrix, load_survey, to_family,
                      years_numeric)
from train import MIN_POSITIVES, SEED, sqrt_weights

SURVEY_FILES = {2025: "survey_results_public.csv", 2024: "survey_2024.csv", 2023: "survey_2023.csv",
                2022: "survey_2022.csv", 2021: "survey_2021.csv"}
TEST_YEARS = (2025, 2024)
GATE_MACRO_F1_GAIN = 0.02    # on the 2024 test rows
GATE_ACCURACY_DROP = 0.005   # on the 2025 test rows
ADOPT_D_MACRO_F1_GAIN = 0.01  # variant D, on the 2024 test rows
TOLERANCE = 1e-9             # so a difference of exactly 0.02 or 0.005 is not lost to float rounding


@dataclass(frozen=True)
class Variant:
    name: str
    label: str
    years: tuple          # survey years whose rows are used for training
    questions: str        # "2025" = only the options 2025 asked (NaN becomes 0); "all" = every option, NaN kept
    older_weight: float   # sample-weight multiplier for rows older than 2025
    years_fill: str = "pooled"  # blank YearsCode: "2025" = median of the 2025 usable rows (train.py), "pooled" = all years


BASE_YEARS = (2025, 2024, 2023)
VARIANTS = [
    Variant("A", "2025 only, 2025 questions", (2025,), "2025", 1.0, years_fill="2025"),
    Variant("B", "2023-25, 2025 questions, older x0.5", BASE_YEARS, "2025", 0.5),
    Variant("C1", "2023-25, all questions, older x1.0", BASE_YEARS, "all", 1.0),
    Variant("C0.5", "2023-25, all questions, older x0.5", BASE_YEARS, "all", 0.5),
]


class Data:
    """Stacked survey years, their features, and the per-year train/test split."""

    def __init__(self, data_dir, years):
        frames, self.asked = [], {}
        for year in years:
            frame, self.asked[year] = load_survey(os.path.join(data_dir, SURVEY_FILES[year]), year)
            frames.append(frame)
            print(f"  {year}: {len(frame):>6,} usable rows  {frame['family'].value_counts().to_dict()}", flush=True)
        self.df = pd.concat(frames, ignore_index=True)
        X = build_all_questions_matrix(self.df, self.asked)
        keep = [c for c in X.columns if c == YEARS_COL or X[c].sum() >= MIN_POSITIVES]  # sum() ignores NaN
        self.X = X[keep]
        # The same matrix with a blank YearsCode filled by the 2025 median, for the 2025-only model (variant A).
        years_code = years_numeric(self.df[YEARS_COL])
        median_2025 = float(years_code[self.df["year"] == 2025].median())
        self.X_2025_median = build_all_questions_matrix(self.df, self.asked, columns=keep, years_median=median_2025)
        print(f"  blank YearsCode filled with {float(years_code.median()):g} (all years) or {median_2025:g} (2025 only)",
              flush=True)
        self.y = self.df["family"].to_numpy()
        self.year = self.df["year"].to_numpy()
        self.train_idx = {}
        self.test_idx = {}
        for y in years:
            rows = np.flatnonzero(self.year == y)
            if y in TEST_YEARS:
                tr, te = train_test_split(np.arange(len(rows)), test_size=0.2, stratify=self.y[rows], random_state=SEED)
                self.train_idx[y], self.test_idx[y] = rows[tr], rows[te]
            else:
                self.train_idx[y] = rows
        # Columns a 2025-questions-only model may use: the options 2025 asked, plus education and years.
        self.cols_2025 = [c for c in self.X.columns if not self.X.loc[self.year == 2025, c].isna().all()]
        print(f"  features: {self.X.shape[1]} (2025 asked {len(self.cols_2025)})", flush=True)

    def matrix(self, variant):
        return self.X_2025_median if variant.years_fill == "2025" else self.X

    def split_matches_train_py(self, data_dir):
        """True if the 2025 test rows are exactly the rows train.py holds out of the 2025 survey."""
        raw = pd.read_csv(os.path.join(data_dir, SURVEY_FILES[2025]), usecols=["ResponseId", TARGET_COL], low_memory=False)
        raw["family"] = raw[TARGET_COL].map(to_family)
        usable = raw[raw["family"].notna()]
        _, te = train_test_split(np.arange(len(usable)), test_size=0.2, stratify=usable["family"].to_numpy(),
                                 random_state=SEED)
        ours = self.df.loc[self.test_idx[2025], "ResponseId"]
        return set(usable["ResponseId"].iloc[te]) == set(ours)


def fit(data, variant):
    """Train one variant; returns the model and the feature columns it uses."""
    cols = data.cols_2025 if variant.questions == "2025" else list(data.X.columns)
    train = np.concatenate([data.train_idx[y] for y in variant.years])
    X = data.matrix(variant).loc[train, cols]
    X = X.fillna(0.0) if variant.questions == "2025" else X
    y = data.y[train]
    weight = sqrt_weights(y) * np.where(data.year[train] == 2025, 1.0, variant.older_weight)
    model = HistGradientBoostingClassifier(random_state=SEED).fit(X, y, sample_weight=weight)
    return model, cols, len(train)


def score(data, model, cols, variant, year, train_majority):
    """Metrics for one test set (the held-out rows of `year`), encoded the way the variant was trained."""
    te = data.test_idx[year]
    X = data.matrix(variant).loc[te, cols]
    X = X.fillna(0.0) if variant.questions == "2025" else X
    y = data.y[te]
    proba = model.predict_proba(X)
    pred = model.classes_[proba.argmax(axis=1)]
    junior = X[YEARS_COL].to_numpy() <= 2
    return {
        "n": len(te),
        "accuracy": accuracy_score(y, pred),
        "macro_f1": f1_score(y, pred, average="macro"),
        "top3": top_k_accuracy_score(y, proba, k=3, labels=model.classes_),
        "f1": dict(zip(model.classes_, f1_score(y, pred, average=None, labels=model.classes_))),
        "junior_n": int(junior.sum()),
        "junior_accuracy": accuracy_score(y[junior], pred[junior]),
        "majority": train_majority,
        "baseline": float((y == train_majority).mean()),
    }


def run_variant(data, variant):
    model, cols, n_train = fit(data, variant)
    majority = {y: pd.Series(data.y[data.train_idx[y]]).value_counts().idxmax() for y in TEST_YEARS}
    result = {"variant": variant, "train_rows": n_train}
    for year in TEST_YEARS:
        result[year] = score(data, model, cols, variant, year, majority[year])
    print_row(result)
    return result


def print_row(r):
    for year in TEST_YEARS:
        m = r[year]
        f1s = " ".join(f"{k.split('/')[0].split(' ')[0][:6]} {m['f1'][k]:.2f}" for k in FAMILIES)
        print(f"{r['variant'].name:<5} train {r['train_rows']:>7,} | {year} test: acc {m['accuracy']:.3f} "
              f"macroF1 {m['macro_f1']:.3f} top3 {m['top3']:.3f} | 0-2y acc {m['junior_accuracy']:.3f} "
              f"(n={m['junior_n']}) | F1 {f1s}", flush=True)


def passes_gate(candidate, reference):
    """The D1 gate: returns (passes, macro F1 gain on 2024 rows, accuracy change on 2025 rows)."""
    f1_gain = candidate[2024]["macro_f1"] - reference[2024]["macro_f1"]
    acc_change = candidate[2025]["accuracy"] - reference[2025]["accuracy"]
    ok = f1_gain >= GATE_MACRO_F1_GAIN - TOLERANCE and acc_change >= -GATE_ACCURACY_DROP - TOLERANCE
    return ok, f1_gain, acc_change


def choose_winner(results):
    """Apply the gate to the all-questions variants; returns (winner result, text lines explaining the verdict)."""
    ref = results["A"]
    lines, passing = [], []
    for name in ("C1", "C0.5"):
        ok, f1_gain, acc_change = passes_gate(results[name], ref)
        lines.append(f"{name:<5} 2024 macro F1 {f1_gain:+.3f} vs A (need >= +{GATE_MACRO_F1_GAIN:.2f}); "
                     f"2025 accuracy {acc_change * 100:+.2f} pt vs A (need >= -{GATE_ACCURACY_DROP * 100:.1f}) "
                     f"-> {'PASS' if ok else 'FAIL'}")
        if ok:
            passing.append(results[name])
    if passing:
        winner = max(passing, key=lambda r: (r[2024]["macro_f1"], r[2025]["accuracy"]))
        lines.append(f"Winner: {winner['variant'].name} ({winner['variant'].label})"
                     + (" - best 2024 macro F1 of the passing variants" if len(passing) > 1 else ""))
    else:
        winner = results["B"]
        lines.append("No all-questions variant passes the gate. Fallback winner: "
                     f"B ({winner['variant'].label})")
    return winner, lines


def print_baselines(results):
    print()
    for year in TEST_YEARS:
        m = results["A"][year]
        print(f"{year} test rows: n={m['n']:,}, majority baseline ({m['majority']}) {m['baseline']:.3f}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data-dir", default=".", help="folder holding the survey CSVs (default: current folder)")
    ap.add_argument("--with-2021-2022", action="store_true", help="also run variant D (stretch)")
    args = ap.parse_args()

    print("Loading 2025, 2024, 2023")
    data = Data(args.data_dir, BASE_YEARS)
    print(f"2025 test rows identical to train.py's: {data.split_matches_train_py(args.data_dir)}\n")

    results = {v.name: run_variant(data, v) for v in VARIANTS}
    print_baselines(results)
    winner, lines = choose_winner(results)
    print("\nD1 gate")
    print("\n".join(lines))

    if args.with_2021_2022:
        wv = winner["variant"]
        print(f"\nVariant D = {wv.name} plus 2021-22 rows (older x{wv.older_weight})")
        data_d = Data(args.data_dir, BASE_YEARS + (2022, 2021))
        d = Variant("D", f"{wv.label} + 2021-22", BASE_YEARS + (2022, 2021), wv.questions, wv.older_weight)
        d_result = run_variant(data_d, d)
        f1_gain = d_result[2024]["macro_f1"] - winner[2024]["macro_f1"]
        acc_change = d_result[2025]["accuracy"] - winner[2025]["accuracy"]
        adopt = f1_gain >= ADOPT_D_MACRO_F1_GAIN - TOLERANCE and acc_change >= -GATE_ACCURACY_DROP - TOLERANCE
        print(f"D vs {wv.name}: 2024 macro F1 {f1_gain:+.3f} (need >= +{ADOPT_D_MACRO_F1_GAIN:.2f}); "
              f"2025 accuracy {acc_change * 100:+.2f} pt (need >= -{GATE_ACCURACY_DROP * 100:.1f}) "
              f"-> {'ADOPT D' if adopt else 'keep ' + wv.name}")
        if adopt:
            winner = d_result

    wv = winner["variant"]
    print(f"\nFINAL: variant {wv.name} - {wv.label} (questions={wv.questions}, older-weight={wv.older_weight}, "
          f"years={'+'.join(str(y) for y in wv.years)})")


if __name__ == "__main__":
    main()
