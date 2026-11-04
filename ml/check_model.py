"""Independent checks on the shipped model bundle: re-score both test sets, fair baselines, shuffled-label control,
bootstrap intervals, 5-fold cross-validation, and whether the app's match % can be read literally.

Run from ml/ after train.py (several minutes: it trains the control and the five cross-validation models):
    python check_model.py [--model models/pathfinder_model.joblib] [--data-dir .]

With --export-calibration PATH it also writes the app's calibration.json (how often the top family was right at each
displayed score, from the 2025 test rows). Add --calibration-only to write it and stop before the slow checks.

It rebuilds the data from the survey files named in the bundle and refuses to go on if their SHA-256 differs.
Exits with status 1 if the re-score does not equal the numbers train.py saved.
joblib is pickle: only load a bundle your own team trained.
"""
import argparse
import json
import os
import sys

import joblib
import numpy as np
import pandas as pd
from sklearn.metrics import accuracy_score, f1_score
from sklearn.model_selection import StratifiedKFold

from features import YEARS_COL
from train import DEFAULT_OUT, PRIMARY_YEAR, SEED, TEST_YEARS, fit_model, load_dataset, model_input, score

TOLERANCE = 1e-9   # the re-score uses the same model and rows, so it must reproduce train.py's numbers
METRICS = [("accuracy", "accuracy"), ("macro_f1", "macro F1"), ("top3", "top-3")]
SCORE_BANDS = [(0, 40), (40, 60), (60, 80), (80, 90), (90, 100)]   # the top family's score as the app shows it, in %
EARLY_CAREER_MAX_YEARS = 2                                          # "first two years of coding" in the app's caveat


def macro_f1_from_codes(true, pred, k):
    """Macro F1 from integer class codes 0..k-1, fast enough for 1,000 bootstrap resamples. A class with no true and no
    predicted rows scores 0, as scikit-learn does."""
    cm = np.bincount(np.asarray(true) * k + np.asarray(pred), minlength=k * k).reshape(k, k)
    tp = np.diag(cm)
    denominator = 2 * tp + (cm.sum(axis=0) - tp) + (cm.sum(axis=1) - tp)
    return float(np.divide(2 * tp, denominator, out=np.zeros(k), where=denominator > 0).mean())


def shown_percent(top_proba):
    """The whole percent the app shows for a top score: serve.py rounds to one decimal, the app rounds that half up."""
    return np.floor(np.round(np.asarray(top_proba) * 100, 1) + 0.5).astype(int)


def calibration_export(top_proba, right, years_code, model_version, test_year):
    """The app's calibration.json: how often the top family was the developer's real family at each displayed score.

    top_proba: the top family's probability for each test row. right: whether that family was correct.
    years_code: years of coding for each test row. The five bands run 0-100 with no gap; a score belongs to the band
    with min <= score < max, and 100 to the last one. A band with no rows has top1_correct null (the app ignores it).
    early_career is the same rows with years coding at or under EARLY_CAREER_MAX_YEARS.
    """
    shown, right = shown_percent(top_proba), np.asarray(right, dtype=bool)
    last_max = SCORE_BANDS[-1][1]
    bands = []
    for lo, hi in SCORE_BANDS:
        inside = (shown >= lo) & ((shown < hi) | (hi == last_max))
        n = int(inside.sum())
        bands.append({"min": lo, "max": hi, "top1_correct": round(float(right[inside].mean()), 4) if n else None,
                      "n": n})
    early = np.asarray(years_code) <= EARLY_CAREER_MAX_YEARS
    n_early = int(early.sum())
    return {
        "model_version": model_version,
        "test_year": test_year,
        "bands": bands,
        "early_career": {"max_years": EARLY_CAREER_MAX_YEARS,
                         "top1_correct": round(float(right[early].mean()), 4) if n_early else None,
                         "n": n_early},
    }


def bootstrap_intervals(true_codes, proba, rng, resamples=1000):
    """95% bootstrap intervals for accuracy, macro F1 and top-3 on one test set."""
    k = proba.shape[1]
    pred = proba.argmax(axis=1)
    hit3 = (np.argsort(-proba, axis=1)[:, :3] == true_codes[:, None]).any(axis=1)
    draws = {"accuracy": [], "macro_f1": [], "top3": []}
    for _ in range(resamples):
        i = rng.integers(0, len(true_codes), len(true_codes))
        draws["accuracy"].append((pred[i] == true_codes[i]).mean())
        draws["top3"].append(hit3[i].mean())
        draws["macro_f1"].append(macro_f1_from_codes(true_codes[i], pred[i], k))
    return {name: tuple(np.percentile(values, [2.5, 97.5])) for name, values in draws.items()}


def cross_validate(data, older_weight, folds=5):
    """5-fold cross-validation that mirrors the final model: the 2025 and 2024 rows are each cut into 5 stratified folds,
    and fold k of both years is held out while every other 2025 and 2024 row and all older rows train."""
    years = [y for y in TEST_YEARS if y in data.test_idx]
    held = {y: [] for y in years}
    for y in years:
        rows = np.flatnonzero(data.year == y)
        for _, test in StratifiedKFold(folds, shuffle=True, random_state=SEED).split(rows, data.y[rows]):
            held[y].append(rows[test])
    older = [data.train_idx[y] for y in data.train_idx if y not in years]
    results = {y: [] for y in years}
    for k in range(folds):
        train = np.concatenate([np.setdiff1d(np.flatnonzero(data.year == y), held[y][k]) for y in years] + older)
        model = fit_model(model_input(data.X.iloc[train], data.questions), data.y[train], data.year[train], older_weight)
        majority = pd.Series(data.y[train]).value_counts().idxmax()
        for y in years:
            rows = held[y][k]
            results[y].append(score(model, model_input(data.X.iloc[rows], data.questions), data.y[rows], majority)[0])
        print(f"   fold {k + 1}/{folds} done", file=sys.stderr, flush=True)
    return results


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--model", default=DEFAULT_OUT)
    ap.add_argument("--data-dir", default=".", help="folder holding the survey CSVs (default: current folder)")
    ap.add_argument("--export-calibration", metavar="PATH",
                    help="write the app's calibration.json (score bands and the early-career figure) to PATH")
    ap.add_argument("--calibration-only", action="store_true",
                    help="with --export-calibration: stop after the re-score instead of running the slow checks")
    args = ap.parse_args(argv)
    if args.calibration_only and not args.export_calibration:
        ap.error("--calibration-only needs --export-calibration PATH")

    bundle = joblib.load(args.model)   # a bundle this team trained
    model, meta = bundle["model"], bundle["meta"]
    paths = {year: os.path.join(args.data_dir, name) for year, name in meta["data_files"].items()}
    data = load_dataset(paths[PRIMARY_YEAR], [p for y, p in paths.items() if y != PRIMARY_YEAR], meta["questions"],
                        meta.get("min_positives", 50), verbose=False)
    if data.csv_sha256 != meta["csv_sha256"]:
        sys.exit(f"The survey files differ from the ones the model was trained on:\n  saved {meta['csv_sha256']}\n"
                 f"  found {data.csv_sha256}")
    if list(data.X.columns) != bundle["columns"]:
        sys.exit("The rebuilt feature columns differ from the saved model's columns.")
    X, y, older_weight, questions = data.X, data.y, meta["older_weight"], data.questions
    train = data.train_rows
    years = [yr for yr in TEST_YEARS if yr in data.test_idx]
    test_X = {yr: model_input(X.iloc[data.test_idx[yr]], questions) for yr in years}
    test_y = {yr: y[data.test_idx[yr]] for yr in years}
    problems = []

    print("1. WHAT IS SAVED")
    print(f"   {type(model).__name__}, {model.n_iter_} boosting rounds x {len(model.classes_)} classes, "
          f"{model.n_features_in_} input features")
    by_year = ", ".join(f"{yr}: {n:,}" for yr, n in meta["train_rows_by_year"].items())
    print(f"   version {meta['model_version']}: trained on {meta['train_rows']:,} rows ({by_year}); "
          f"questions={questions}, older weight {older_weight:g}")
    print(f"   survey files match the saved SHA-256: "
          + ", ".join(f"{name} {digest[:12]}…" for name, digest in data.csv_sha256.items()))
    print(f"   blank YearsCode filled with {bundle['years_median']:g} (median of the training rows)")

    print("\n2. SAVED MODEL RE-SCORED on its unseen test rows (must equal the train report)")
    scored = {}
    for yr in years:
        majority = meta["metrics"][yr]["majority"]
        m, pred, proba = score(model, test_X[yr], test_y[yr], majority)
        scored[yr] = (m, pred, proba, majority)
        same = all(abs(m[k] - meta["metrics"][yr][k]) <= TOLERANCE for k in ("accuracy", "macro_f1", "top3", "top5"))
        if not same:
            problems.append(f"{yr} re-score differs from the train report")
        print(f"   {yr} test, n={m['n']:,}: acc {m['accuracy']:.3f}  macro F1 {m['macro_f1']:.3f}  "
              f"top-3 {m['top3']:.3f}  -> {'equals the train report' if same else 'DIFFERS from the train report'}")
    leak = [c for c in X.columns if c.lower().startswith(("devtype", "family", "country", "age"))]
    print(f"   features derived from the answer / Country / Age: {leak or 'none'}")
    if leak:
        problems.append("a feature is derived from the answer, Country or Age")

    if args.export_calibration:
        _, pred, proba, _ = scored[PRIMARY_YEAR]
        rows = data.test_idx[PRIMARY_YEAR]
        export = calibration_export(proba.max(axis=1), pred == test_y[PRIMARY_YEAR], X.iloc[rows][YEARS_COL].to_numpy(),
                                    meta.get("model_version"), PRIMARY_YEAR)
        with open(args.export_calibration, "w", encoding="utf-8", newline="\n") as f:
            json.dump(export, f, indent=2)
            f.write("\n")
        print(f"   wrote {args.export_calibration} ({PRIMARY_YEAR} test rows, version {export['model_version']})")
        if args.calibration_only:
            if problems:
                print("\nPROBLEMS: " + "; ".join(problems))
                sys.exit(1)
            return

    print("\n3. FAIR BASELINES (same test rows; the biggest families are read from that year's training rows)")
    for yr in years:
        order = pd.Series(y[data.train_idx[yr]]).value_counts().index.tolist()
        always = np.full(len(test_y[yr]), order[0])
        print(f"   {yr}: always say '{order[0]}': acc {accuracy_score(test_y[yr], always):.3f}  "
              f"macro F1 {f1_score(test_y[yr], always, average='macro', zero_division=0):.3f};  "
              f"always list the 3 biggest families: top-3 {np.isin(test_y[yr], order[:3]).mean():.3f} "
              f"({', '.join(order[:3])})")

    print("\n4. SHUFFLED-LABEL CONTROL (same pipeline, answers scrambled: any real model must beat this; "
          "it should sit at the baselines)")
    rng = np.random.default_rng(0)
    shuffled = rng.permutation(y[train])
    control = fit_model(model_input(X.iloc[train], questions), shuffled, data.year[train], older_weight)
    for yr in years:
        m, _, _ = score(control, test_X[yr], test_y[yr], scored[yr][3])
        print(f"   {yr}: acc {m['accuracy']:.3f}  macro F1 {m['macro_f1']:.3f}  top-3 {m['top3']:.3f}   "
              f"(majority baseline acc {m['baseline']:.3f})")

    print("\n5. HOW SURE ARE THE NUMBERS")
    for yr in years:
        codes = np.searchsorted(model.classes_, test_y[yr])
        intervals = bootstrap_intervals(codes, scored[yr][2], rng)
        for key, name in METRICS:
            lo, hi = intervals[key]
            print(f"   {yr}: 95% bootstrap interval, {name:<8}: {lo:.3f} - {hi:.3f}")
    print("   5-fold cross-validation (fold k of the 2025 and 2024 rows held out, everything else trains):")
    folds = cross_validate(data, older_weight)
    for yr in years:
        print(f"   {yr}: " + "  ".join(f"{name} {np.mean([f[key] for f in folds[yr]]):.3f} ± "
                                       f"{np.std([f[key] for f in folds[yr]]):.3f}" for key, name in METRICS))

    print("\n6. CAN THE APP'S 'MATCH %' BE READ LITERALLY? (top family's score vs how often it is right)")
    for yr in years:
        _, pred, proba, _ = scored[yr]
        top, right = proba.max(axis=1), pred == test_y[yr]
        print(f"   {yr} test:")
        for lo, hi in SCORE_BANDS:
            band = (top >= lo / 100) & ((top < hi / 100) | (hi == SCORE_BANDS[-1][1]))
            if band.sum():
                print(f"     app shows {lo:>2}-{hi}%: n={band.sum():>5}  "
                      f"right {right[band].mean():.0%}  (avg score {top[band].mean():.0%})")

    if problems:
        print("\nPROBLEMS: " + "; ".join(problems))
        sys.exit(1)


if __name__ == "__main__":
    main()
