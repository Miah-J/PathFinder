"""How should the app encode a student who skips the Interests (want to work with) step? Evaluation only.

Usage (from ml/):
    python experiments/skip_check.py --model models/candidates/hgb-plain-prior-2026-thin1-wants.joblib \
        --base models/candidates/hgb-plain-prior-2026.joblib --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv

Scores the wants model on the 2025, 2024 and 2026_asked test rows with full skills under three want patterns: the
respondents' real wants, every want cell 0 ("asked, none ticked"), and every want cell missing. Each is compared with
the base model (no wants) on the same rows with evaluate.paired_bootstrap. Also counts the test rows that tick 0, 1 or
2 of the model's have options, and per question whether those rows were not asked it, asked and ticked none, or ticked.
Writes experiments/reports/skip-check.json. Nothing is trained.
"""
import argparse
import json
import os
import sys

import joblib
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from evaluate import (REPORT_DIR, _majority, bundle_dataset, metrics, paired_bootstrap, same_rows,   # noqa: E402
                      scored_sets, scorer)
from features import QUESTION_COLS, WANT_COLS   # noqa: E402
from train import model_input   # noqa: E402

SETS = ("2025", "2024", "2026_asked")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--model", required=True)
    ap.add_argument("--base", required=True)
    ap.add_argument("--data-dir", required=True)
    ap.add_argument("--csv-2026", required=True)
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")

    bundle, base = joblib.load(args.model), joblib.load(args.base)   # bundles this team trained
    data = bundle_dataset(bundle, args.data_dir, args.csv_2026)
    base_data = bundle_dataset(base, args.data_dir, args.csv_2026)
    if not same_rows(data, base_data):
        sys.exit("The two bundles were not trained on the same rows and split.")
    model, base_model = scorer(bundle), scorer(base)
    classes = np.unique(data.y)
    wants = [c for c in data.X.columns if c.split("_")[0] in WANT_COLS]
    report = {"model": bundle["meta"]["model_version"], "base": base["meta"]["model_version"],
              "command": "python experiments/skip_check.py " + " ".join(argv if argv is not None else sys.argv[1:]),
              "want_columns": len(wants), "patterns": {}, "few_skills": {}}

    rows_of = scored_sets(data)
    for key in SETS:
        rows, year = rows_of[key]
        y = data.y[rows]
        p_base = np.asarray(base_model.predict_proba(model_input(base_data.X.iloc[rows], base_data.questions)))
        out = {"base": metrics(y, p_base, classes, _majority(data, year))}
        out["base"].pop("per_class")
        print(f"\n{key} (n {len(rows):,})  base (no wants)  acc {out['base']['accuracy']:.4f}  "
              f"F1 {out['base']['macro_f1']:.4f}  top3 {out['base']['top3']:.4f}")
        for pattern in ("real", "zeros", "missing"):
            X = data.X.iloc[rows].copy()
            if pattern == "zeros":
                X[wants] = 0.0
            elif pattern == "missing":
                X[wants] = np.nan
            p = np.asarray(model.predict_proba(model_input(X, data.questions)))
            m = metrics(y, p, classes, _majority(data, year))
            m.pop("per_class")
            m["paired_vs_base"] = paired_bootstrap(y, p_base, p, classes)
            out[pattern] = m
            d = m["paired_vs_base"]
            print(f"  wants {pattern:<8} acc {m['accuracy']:.4f}  F1 {m['macro_f1']:.4f}  top3 {m['top3']:.4f}   minus base: "
                  + "   ".join(f"{k} {d[k]['diff']:+.4f} ({d[k]['low']:+.4f} to {d[k]['high']:+.4f})"
                             for k in ("accuracy", "macro_f1", "top3")))
        report["patterns"][key] = out

    # Test rows that tick fewer than 3 of the model's have options, and what they did with each question.
    print("\nTest rows ticking 0, 1 or 2 model skills; per question: not asked / asked, none ticked / ticked")
    for key in ("2025", "2024", "2026"):
        rows, _ = rows_of[key]
        X = data.X.iloc[rows]
        blocks = {q: X[[c for c in X.columns if c.startswith(q + "_")]].to_numpy(dtype=float) for q in QUESTION_COLS}
        ticks = sum(np.nansum(b, axis=1) for b in blocks.values())
        out = {"n": int(len(rows))}
        for t in (0, 1, 2):
            inside = ticks == t
            per_q = {}
            for q, b in blocks.items():
                not_asked = np.isnan(b[inside]).all(axis=1) if b.shape[1] else np.ones(int(inside.sum()), bool)
                ticked = np.nansum(b[inside], axis=1) > 0
                per_q[q] = {"not_asked": int(not_asked.sum()), "asked_none": int((~not_asked & ~ticked).sum()),
                            "ticked": int(ticked.sum())}
            out[str(t)] = {"n": int(inside.sum()), "questions": per_q}
            print(f"  {key} {t} skills: {int(inside.sum()):,} rows   " + "   ".join(
                f"{q.replace('HaveWorkedWith', '')} {v['not_asked']}/{v['asked_none']}/{v['ticked']}"
                for q, v in per_q.items()))
        report["few_skills"][key] = out

    os.makedirs(REPORT_DIR, exist_ok=True)
    path = os.path.join(REPORT_DIR, "skip-check.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=1, ensure_ascii=False)
    print(f"\nReport written to {path}")


if __name__ == "__main__":
    main()
