"""Gate for the skip-aware single model: can one model replace the pair (wants model + no-wants model)?

Usage (from ml/):
    python experiments/skip_gate.py --skip <skip-aware bundle> --wants-side <wants bundle> --nowants-side <no-wants
        bundle> --oof-wants <npz> --oof-nowants <npz> --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv

Rule (set by the controller on 12 Nov 2026, before the model was trained): the single model replaces the pair only if,
against each side on that side's own inputs, no accuracy or macro F1 interval on 2025 or 2024 lies wholly below 0,
and the 2025 early-career accuracy interval (out of fold) does not either.
- "Answered" comparison: the single model with each row's real wants against the wants model.
- "Skipped" comparison: the single model with every want cell missing (how the app encodes a skip for it) against the
  no-wants model.
The early-career rows are scored out of fold: the single model is cross-fitted on the same folds as the pair's saved
out-of-fold predictions (evaluate.py --save-oof), and each held fold is predicted twice, with real and missing wants.
Writes experiments/reports/gate-skip-aware.json. Paired intervals: evaluate.paired_bootstrap (2,000 resamples).
"""
import argparse
import json
import os
import sys

import joblib
import numpy as np
from sklearn.model_selection import StratifiedKFold

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from evaluate import (EARLY_CAREER_MAX_YEARS, REPORT_DIR, _majority, bundle_dataset, bundle_recipe, metrics,   # noqa: E402
                      paired_bootstrap, same_rows, scored_sets, scorer)
from features import WANT_COLS, YEARS_COL   # noqa: E402
from train import SEED, model_input   # noqa: E402

SETS = ("2025", "2024", "2026", "2026_asked")
GATED = ("2025", "2024")


def masked(X, wants):
    X = X.copy()
    X[wants] = np.nan
    return X


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    for flag in ("--skip", "--wants-side", "--nowants-side", "--oof-wants", "--oof-nowants", "--data-dir", "--csv-2026"):
        ap.add_argument(flag, required=True)
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    skip, side_a, side_b = (joblib.load(p) for p in (args.skip, args.wants_side, args.nowants_side))   # our bundles
    data = bundle_dataset(skip, args.data_dir, args.csv_2026)
    data_b = bundle_dataset(side_b, args.data_dir, args.csv_2026)
    if list(side_a["columns"]) != list(data.X.columns):
        sys.exit("The wants side must read the single model's columns.")
    if not same_rows(data, data_b):
        sys.exit("The no-wants side was trained on other rows.")
    wants = [c for c in data.X.columns if c.split("_")[0] in WANT_COLS]
    classes = np.unique(data.y)
    m_skip, m_a, m_b = scorer(skip), scorer(side_a), scorer(side_b)
    report = {"skip": skip["meta"]["model_version"], "wants_side": side_a["meta"]["model_version"],
              "nowants_side": side_b["meta"]["model_version"],
              "command": "python experiments/skip_gate.py " + " ".join(argv if argv is not None else sys.argv[1:]),
              "test": {}, "early_career": {}}

    rows_of = scored_sets(data)
    for key in SETS:
        rows, year = rows_of[key]
        y, X = data.y[rows], model_input(data.X.iloc[rows], data.questions)
        Xb = model_input(data_b.X.iloc[rows], data_b.questions)
        p = {"single_answered": m_skip.predict_proba(X), "wants_side": m_a.predict_proba(X),
             "single_skipped": m_skip.predict_proba(masked(X, wants)), "nowants_side": m_b.predict_proba(Xb)}
        out = {}
        for k, v in p.items():
            m = metrics(y, v, classes, _majority(data, year))
            m.pop("per_class")
            out[k] = m
        out["answered_vs_wants_side"] = paired_bootstrap(y, p["wants_side"], p["single_answered"], classes)
        out["skipped_vs_nowants_side"] = paired_bootstrap(y, p["nowants_side"], p["single_skipped"], classes)
        report["test"][key] = out
        for comp in ("answered_vs_wants_side", "skipped_vs_nowants_side"):
            d = out[comp]
            print(f"{key:<10} {comp:<24} " + "   ".join(f"{m} {d[m]['diff']:+.4f} ({d[m]['low']:+.4f} to "
                                                       f"{d[m]['high']:+.4f})" for m in ("accuracy", "macro_f1", "top3")))

    # Early career, out of fold on the pair's folds.
    train = np.asarray(data.train_rows)
    saved = {}
    for side, path in (("wants_side", args.oof_wants), ("nowants_side", args.oof_nowants)):
        z = np.load(path, allow_pickle=False)
        if not np.array_equal(z["rows"], train) or list(z["classes"]) != list(classes):
            sys.exit(f"{path} holds other rows or classes.")
        saved[side] = z["oof"]
    make = bundle_recipe(skip)
    oof_real, oof_masked = np.zeros((len(train), len(classes))), np.zeros((len(train), len(classes)))
    for f, (fit_part, held) in enumerate(StratifiedKFold(5, shuffle=True, random_state=SEED).split(train, data.y[train])):
        fit_rows, held_rows = train[fit_part], train[held]
        model = make(model_input(data.X.iloc[fit_rows], data.questions), data.y[fit_rows], data.year[fit_rows])
        Xh = model_input(data.X.iloc[held_rows], data.questions)
        oof_real[held], oof_masked[held] = model.predict_proba(Xh), model.predict_proba(masked(Xh, wants))
        print(f"   cross-fit fold {f + 1}/5 done", file=sys.stderr, flush=True)
    early = data.X.iloc[train][YEARS_COL].to_numpy() <= EARLY_CAREER_MAX_YEARS
    years = data.year[train]
    for label, rows in [*((str(yr), early & (years == yr)) for yr in sorted(data.train_idx, reverse=True)),
                        ("pooled", early)]:
        y = data.y[train][rows]
        report["early_career"][label] = {
            "n": int(rows.sum()),
            "answered_vs_wants_side": paired_bootstrap(y, saved["wants_side"][rows], oof_real[rows], classes),
            "skipped_vs_nowants_side": paired_bootstrap(y, saved["nowants_side"][rows], oof_masked[rows], classes)}
        for comp in ("answered_vs_wants_side", "skipped_vs_nowants_side"):
            d = report["early_career"][label][comp]["accuracy"]
            print(f"early {label:<7} n {int(rows.sum()):>5} {comp:<24} accuracy {d['diff']:+.4f} "
                  f"({d['low']:+.4f} to {d['high']:+.4f})")

    below = [f"{key} {comp} {m}" for key in GATED for comp in ("answered_vs_wants_side", "skipped_vs_nowants_side")
             for m in ("accuracy", "macro_f1") if report["test"][key][comp][m]["high"] < 0]
    below += [f"early 2025 {comp} accuracy" for comp in ("answered_vs_wants_side", "skipped_vs_nowants_side")
              if report["early_career"]["2025"][comp]["accuracy"]["high"] < 0]
    report["gate"] = {"replaces_pair": not below, "wholly_below_zero": below}
    print(f"Gate: {'the single model REPLACES the pair' if not below else 'the pair STAYS'}  {below}")
    os.makedirs(REPORT_DIR, exist_ok=True)
    with open(os.path.join(REPORT_DIR, "gate-skip-aware.json"), "w", encoding="utf-8") as fh:
        json.dump(report, fh, indent=1)


if __name__ == "__main__":
    main()
