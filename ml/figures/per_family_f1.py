"""F1 of the deployed model for each career family, on both held-out test sets.

Run from ml/:  python figures/per_family_f1.py   (reads metrics.json from train.py)
Writes figures/out/per_family_f1.png and .svg, and figures/out/per_family.csv (precision, recall, F1 and rows per family
and test set) for the Phase 2 joint display in docs/evaluation/data-and-analysis-plan.md.
"""
import csv
import os

import matplotlib.pyplot as plt
import numpy as np

import _style as st


def write_csv(metrics, families, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    path = os.path.join(out_dir, "per_family.csv")
    with open(path, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        header = ["family"]
        for year in st.TEST_SETS:
            header += [f"f1_{year}", f"precision_{year}", f"recall_{year}", f"test_rows_{year}"]
        writer.writerow(header)
        for family in families:
            row = [family]
            for year in st.TEST_SETS:
                c = metrics["test_sets"][year]["per_class"][family]
                row += [f"{c['f1-score']:.3f}", f"{c['precision']:.3f}", f"{c['recall']:.3f}", int(c["support"])]
            writer.writerow(row)
    print(f"wrote {path}")


def main():
    args = st.args_with_metrics(__doc__.split("\n")[0])
    metrics = st.load_metrics(args.metrics)
    per_class = {year: metrics["test_sets"][year]["per_class"] for year in st.TEST_SETS}
    families = sorted(per_class["2025"], key=lambda f: -per_class["2025"][f]["f1-score"])

    fig, ax = plt.subplots(figsize=(10, 5.2))
    y = np.arange(len(families))[::-1]                              # highest 2025 F1 at the top
    height = 0.36
    for offset, year in ((height / 2 + 0.01, "2025"), (-height / 2 - 0.01, "2024")):
        values = [per_class[year][f]["f1-score"] for f in families]
        ax.barh(y + offset, values, height, color=st.SERIES[year], zorder=2,
                label=f"{year} test set")
        for yi, v in zip(y, values):
            ax.text(v + 0.008, yi + offset, f"{v:.3f}", va="center", ha="left", fontsize=9.5, color=st.INK)
    labels = [f"{f}\n{int(per_class['2025'][f]['support']):,} / {int(per_class['2024'][f]['support']):,} test rows"
              for f in families]
    ax.set_yticks(y, labels)
    ax.set_xlim(0, 1.0)
    ax.set_xlabel("F1 score (0 to 1)")
    st.tidy(ax, "x")
    ax.legend(loc="lower right", frameon=False)
    ax.set_title("F1 by career family, deployed model, held-out survey respondents", fontsize=13, pad=12)
    st.save(fig, args.out, "per_family_f1")
    write_csv(metrics, families, args.out)


if __name__ == "__main__":
    main()
