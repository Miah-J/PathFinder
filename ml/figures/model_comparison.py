"""Model comparison on both held-out test sets: accuracy, macro F1 and top-3 accuracy, each against its baseline.

Run from ml/:  python figures/model_comparison.py   (reads metrics.json from train.py --compare)
Writes figures/out/model_comparison_{accuracy,macro_f1,top3}.png and .svg.

Baselines, computed from the same metrics.json for each test set:
  accuracy  - always predict the largest family (Web Developer): its share of the test rows
  macro F1  - the same predictor's macro F1: 2p / (1 + p) for the largest family (share p), 0 for the others, averaged
  top-3     - always list the three largest families: their combined share of the test rows
"""
import matplotlib.pyplot as plt

import _style as st

LABELS = {
    "Logistic Regression": "Logistic regression",
    "Random Forest (300 trees)": "Random forest (300 trees)",
    "HGB, no weights": "Gradient boosting, no weights",
    "HGB, inverse-frequency weights": "Gradient boosting, inverse weights",
    "HGB, sqrt-dampened weights (shipped)": "Gradient boosting, sqrt weights (deployed)",
}

METRICS = [
    ("accuracy", "Accuracy", "{:.1%}", "Always Web Developer"),
    ("macro_f1", "Macro F1", "{:.3f}", "Always Web Developer"),
    ("top3", "Top-3 accuracy", "{:.1%}", "Always the 3 largest families"),
]


def baseline(test_set, key):
    share = test_set["metrics"]["baseline"]
    if key == "accuracy":
        return share
    if key == "macro_f1":
        return (2 * share / (1 + share)) / len(test_set["per_class"])
    supports = sorted((c["support"] for c in test_set["per_class"].values()), reverse=True)
    return sum(supports[:3]) / test_set["metrics"]["n"]


def plot(metrics, key, title, fmt, baseline_name, out_dir):
    models = metrics["model_comparison"]
    names = [LABELS.get(m["model"], m["model"]) for m in models]
    deployed = [i for i, m in enumerate(models) if m.get("class_weights") == "sqrt"]
    top = max(m["test_sets"][y][key] for m in models for y in st.TEST_SETS)
    limit = 1.0 if key != "macro_f1" else round(top * 1.25, 1)

    fig, axes = plt.subplots(1, 2, figsize=(12, 3.8), sharex=True, sharey=True)
    for ax, year in zip(axes, st.TEST_SETS):
        values = [m["test_sets"][year][key] for m in models]
        rows = range(len(models))[::-1]                     # first model at the top
        ax.barh(list(rows), values, height=0.56, color=st.SERIES[year], zorder=2)
        for y, v in zip(rows, values):
            ax.text(v + limit * 0.012, y, fmt.format(v), va="center", ha="left", fontsize=10, color=st.INK,
                    bbox=st.LABEL_BOX, zorder=4)
        base = baseline(metrics["test_sets"][year], key)
        ax.axvline(base, color=st.BASELINE, linewidth=1.5, zorder=3)
        ax.text(base + limit * 0.01, len(models) - 0.35, f"{baseline_name}: {fmt.format(base)}", ha="left",
                va="bottom", fontsize=9.5, color=st.INK_2, bbox=st.LABEL_BOX, zorder=4)
        ax.set_title(st.test_set_title(metrics, year), pad=22)
        ax.set_xlim(0, limit)
        ax.set_ylim(-0.6, len(models) - 0.2)
        ax.set_yticks(list(rows), names)
        for label in ax.get_yticklabels():                  # only the left panel shows labels (shared y axis)
            if label.get_text() in {names[i] for i in deployed}:
                label.set_fontweight("semibold")
        if key != "macro_f1":
            st.percent(ax.xaxis)
        st.tidy(ax, "x")
    fig.suptitle(f"{title} by model, held-out survey respondents", x=0.01, ha="left", fontsize=13,
                 fontweight="semibold", y=1.06)
    st.save(fig, out_dir, f"model_comparison_{key}")


def main():
    args = st.args_with_metrics(__doc__.split("\n")[0])
    metrics = st.load_metrics(args.metrics)
    for key, title, fmt, baseline_name in METRICS:
        plot(metrics, key, title, fmt, baseline_name, args.out)


if __name__ == "__main__":
    main()
