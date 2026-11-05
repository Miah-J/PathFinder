"""Accuracy and top-3 accuracy of the deployed model by years of coding, on both held-out test sets.

Run from ml/:  python figures/experience_bands.py   (reads metrics.json from train.py)
Writes figures/out/experience_bands.png and .svg. Each band's baseline is the share of its largest family in that band
(always guessing that family), so a bar is only better than chance where it clears its own baseline.
"""
import matplotlib.pyplot as plt
import numpy as np

import _style as st


def main():
    args = st.args_with_metrics(__doc__.split("\n")[0])
    metrics = st.load_metrics(args.metrics)

    fig, axes = plt.subplots(2, 2, figsize=(12, 7.2), sharey="row")
    for col, year in enumerate(st.TEST_SETS):
        bands = metrics["test_sets"][year]["bands"]
        x = np.arange(len(bands))
        ticks = [f"{b['band']} years\nn = {b['n']:,}" for b in bands]
        colour = st.SERIES[year]

        ax = axes[0, col]
        width = 0.34
        model = [b["accuracy"] for b in bands]
        base = [b["baseline"] for b in bands]
        ax.bar(x - width / 2 - 0.01, model, width, color=colour, label="Deployed model", zorder=2)
        ax.bar(x + width / 2 + 0.01, base, width, color=st.MUTED, label="Largest family in the band (baseline)",
               zorder=2)
        for xi, m, b in zip(x, model, base):
            ax.text(xi - width / 2 - 0.01, m + 0.015, f"{m:.1%}", ha="center", va="bottom", fontsize=9.5, color=st.INK)
            ax.text(xi + width / 2 + 0.01, b + 0.015, f"{b:.1%}", ha="center", va="bottom", fontsize=9.5,
                    color=st.INK_2)
        ax.set_title(f"Accuracy, {st.test_set_title(metrics, year)}")
        ax.set_xticks(x, ticks)
        ax.set_ylim(0, 1.2)                                  # headroom above the bars for the legend
        ax.set_yticks(np.arange(0, 1.01, 0.2))
        st.percent(ax.yaxis)
        st.tidy(ax, "y")
        ax.legend(loc="upper left", ncol=2, frameon=False, fontsize=9.5)

        ax = axes[1, col]
        top3 = [b["top3"] for b in bands]
        ax.bar(x, top3, 0.5, color=colour, zorder=2)
        for xi, v in zip(x, top3):
            ax.text(xi, v + 0.015, f"{v:.1%}", ha="center", va="bottom", fontsize=9.5, color=st.INK)
        ax.set_title(f"Top-3 accuracy, {st.test_set_title(metrics, year)}")
        ax.set_xticks(x, ticks)
        ax.set_ylim(0, 1.08)
        st.percent(ax.yaxis)
        st.tidy(ax, "y")

    fig.suptitle("Deployed model by years of coding, held-out survey respondents", x=0.01, ha="left", fontsize=13,
                 fontweight="semibold")
    fig.tight_layout(h_pad=2.2)
    st.save(fig, args.out, "experience_bands")


if __name__ == "__main__":
    main()
