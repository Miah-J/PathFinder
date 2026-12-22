"""Every table docs/MODEL_CARD.md quotes, for the frozen pair, from one scoring pass (nothing is chosen here).

From ml/:
    python experiments/model_card_tables.py --wants models/candidates/<wants>.joblib \
        --nowants models/candidates/<no-wants>.joblib --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv
Writes experiments/reports/model-card-tables.json and prints the tables as markdown.
Per model and test set: accuracy, macro F1, top-3, log loss, ECE, baseline; per family precision, recall, F1 and
support; accuracy and top-3 by years band; slices (education, Kenya, Africa). The wants model is scored twice: on every
test row with wants as answered (as gated in G4b) and on the rows that picked at least one want (where the app uses
it). joblib is pickle: only load a bundle your own team trained.
"""
import argparse
import json
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from calibrate import population_mask  # noqa: E402
from evaluate import (REPORT_DIR, _majority, _skill_columns, bundle_dataset, in_africa, metrics, scored_sets,  # noqa: E402
                      scorer, slice_metrics)
from features import EDU_COL, YEARS_COL  # noqa: E402
from train import BANDS, model_input  # noqa: E402


def tables(bundle, data, population):
    model = scorer(bundle)
    classes = np.unique(data.y)
    skills = _skill_columns(data.X)
    sets = scored_sets(data)
    for yr in (2025, 2024):
        rows, my = sets[str(yr)]
        n = np.nansum(data.X.iloc[rows][skills].to_numpy(dtype=float), axis=1)
        sets[f"{yr}_asked"] = (rows[n >= 1], my)
    out = {}
    for key, (rows, my) in sets.items():
        rows = rows[population_mask(data.X.iloc[rows], population)]
        X = data.X.iloc[rows]
        p = np.asarray(model.predict_proba(model_input(X, data.questions)))
        y = data.y[rows]
        majority = _majority(data, my)
        m = metrics(y, p, classes, majority)
        years = X[YEARS_COL].to_numpy()
        m["years_bands"] = {band: slice_metrics(y[(years > lo) & (years <= hi)], p[(years > lo) & (years <= hi)],
                                                classes, majority) for band, lo, hi in BANDS}
        sl = {c[len(EDU_COL) + 1:]: X[c].to_numpy() == 1 for c in data.X.columns if c.startswith(EDU_COL + "_")}
        sl["Kenya"] = np.asarray(data.country)[rows] == "Kenya"
        sl["Africa"] = in_africa(np.asarray(data.country)[rows])
        m["slices"] = {name: slice_metrics(y[mask], p[mask], classes, majority) for name, mask in sl.items()}
        out[key] = m
    return out


def md(name, t):
    print(f"\n### {name}\n")
    print("| Set | n | Accuracy | Macro F1 | Top-3 | Log loss | ECE | Baseline |\n|---|---|---|---|---|---|---|---|")
    for key, m in t.items():
        print(f"| {key} | {m['n']:,} | {m['accuracy']:.4f} | {m['macro_f1']:.4f} | {m['top3']:.4f} | "
              f"{m['log_loss']:.4f} | {m['ece']:.4f} | {m['baseline']:.4f} |")
    fams = list(next(iter(t.values()))["per_class"])
    print("\nPer family F1 (support):\n\n| Set | " + " | ".join(fams) + " |\n|---|" + "---|" * len(fams))
    for key, m in t.items():
        print(f"| {key} | " + " | ".join(f"{m['per_class'][f]['f1']:.3f} ({m['per_class'][f]['support']:,})"
                                          for f in fams) + " |")
    print("\nPrecision / recall:\n\n| Set | " + " | ".join(fams) + " |\n|---|" + "---|" * len(fams))
    for key, m in t.items():
        print(f"| {key} | " + " | ".join(f"{m['per_class'][f]['precision']:.3f} / {m['per_class'][f]['recall']:.3f}"
                                          for f in fams) + " |")
    print("\nBy years of coding (n / accuracy / top-3 / band baseline):\n\n| Set | 0-2 | 3-5 | 6-10 | 11+ |\n|---|---|---|---|---|")
    for key, m in t.items():
        print(f"| {key} | " + " | ".join(
            (f"{b['n']:,} / {b['accuracy']:.3f} / {b['top3']:.3f} / {b['baseline']:.3f}" if "accuracy" in b
             else f"{b['n']} (too few)") for b in m["years_bands"].values()) + " |")
    print("\nSlices (n / accuracy / top-3 / baseline; under 30 rows: n only):\n")
    names = list(next(iter(t.values()))["slices"])
    print("| Slice | " + " | ".join(t) + " |\n|---|" + "---|" * len(t))
    for s in names:
        cells = []
        for m in t.values():
            b = m["slices"][s]
            cells.append(f"{b['n']:,} / {b['accuracy']:.3f} / {b['top3']:.3f} / {b['baseline']:.3f}"
                         if "accuracy" in b else f"{b['n']}")
        print(f"| {s} | " + " | ".join(cells) + " |")


def main(argv=None):
    import joblib
    ap = argparse.ArgumentParser()
    ap.add_argument("--wants", required=True)
    ap.add_argument("--nowants", required=True)
    ap.add_argument("--data-dir", default=".")
    ap.add_argument("--csv-2026")
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    report = {}
    for label, path, pops in (("no_wants", args.nowants, ("all",)), ("wants", args.wants, ("all", "wants_answered"))):
        bundle = joblib.load(path)   # a bundle this team trained
        data = bundle_dataset(bundle, args.data_dir, args.csv_2026)
        for pop in pops:
            key = f"{label}:{pop}"
            report[key] = {"model_version": bundle["meta"]["model_version"], "population": pop,
                           "sets": tables(bundle, data, pop)}
            md(f"{bundle['meta']['model_version']} ({pop})", report[key]["sets"])
        del data
    path = os.path.join(REPORT_DIR, "model-card-tables.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=1, ensure_ascii=False)
    print(f"\nwritten {path}")


if __name__ == "__main__":
    main()
