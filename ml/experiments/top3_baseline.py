"""The fair baseline for top-3: how often the true family is one of the three biggest, on the same held-out rows.

From ml/:
    python experiments/top3_baseline.py --model models/candidates/<no-wants>.joblib \
        --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv
Writes experiments/reports/top3-baseline.json. No model is scored: it only counts the families of the test rows, for
every row and by years of coding. The three families are the biggest in the 2025 test rows.
"""
import argparse
import json
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from evaluate import REPORT_DIR, bundle_dataset, scored_sets  # noqa: E402
from features import YEARS_COL  # noqa: E402
from train import BANDS  # noqa: E402


def main(argv=None):
    import joblib
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--data-dir", default=".")
    ap.add_argument("--csv-2026")
    args = ap.parse_args(argv)
    bundle = joblib.load(args.model)   # a bundle I trained
    data = bundle_dataset(bundle, args.data_dir, args.csv_2026)
    sets = scored_sets(data)
    names, counts = np.unique(data.y[sets["2025"][0]], return_counts=True)
    biggest = [str(n) for n in names[np.argsort(-counts)][:3]]
    report = {"families": biggest, "sets": {}}
    for key, (rows, _) in sets.items():
        hit = np.isin(data.y[rows], biggest)
        years = data.X.iloc[rows][YEARS_COL].to_numpy()
        report["sets"][key] = {"n": len(rows), "top3_baseline": round(float(hit.mean()), 4), "years_bands": {
            band: {"n": int(m.sum()), "top3_baseline": round(float(hit[m].mean()), 4)}
            for band, lo, hi in BANDS for m in [(years > lo) & (years <= hi)] if m.any()}}
    path = os.path.join(REPORT_DIR, "top3-baseline.json")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(report, f, indent=1)
        f.write("\n")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
