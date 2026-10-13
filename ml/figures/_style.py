"""Shared look and data loading for the Deliverable 3 figures.

Colours: one hue per test set (2025 blue, 2024 orange), checked for colour-blind separation and contrast on the light
chart surface; baselines are neutral reference lines; all text uses ink colours, never a series colour.
"""
import argparse
import json
import os

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
from matplotlib.ticker import FuncFormatter  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_METRICS = os.path.join(os.path.dirname(HERE), "metrics.json")
OUT_DIR = os.path.join(HERE, "out")

SURFACE = "#fcfcfb"
INK = "#0b0b0b"
INK_2 = "#52514e"
MUTED = "#898781"
GRID = "#e1e0d9"
AXIS = "#c3c2b7"
BASELINE = "#52514e"
SERIES = {"2025": "#2a78d6", "2024": "#eb6834"}
TEST_SETS = ["2025", "2024"]
LABEL_BOX = {"facecolor": SURFACE, "edgecolor": "none", "pad": 1.5}   # keeps reference lines from crossing text

plt.rcParams.update({
    "font.family": "sans-serif",
    "font.sans-serif": ["Segoe UI", "DejaVu Sans", "Arial"],
    "font.size": 11,
    "text.color": INK,
    "axes.labelcolor": INK_2,
    "axes.edgecolor": AXIS,
    "axes.facecolor": SURFACE,
    "figure.facecolor": SURFACE,
    "xtick.color": INK_2,
    "ytick.color": INK_2,
    "axes.titlesize": 12,
    "axes.titleweight": "semibold",
    "axes.titlelocation": "left",
    "svg.fonttype": "none",            # SVG text stays text, editable in slides
})


def args_with_metrics(description):
    parser = argparse.ArgumentParser(description=description)
    parser.add_argument("--metrics", default=DEFAULT_METRICS,
                        help="metrics.json written by train.py (default: ml/metrics.json)")
    parser.add_argument("--out", default=OUT_DIR, help="folder for the PNG and SVG files (default: ml/figures/out)")
    return parser.parse_args()


def load_metrics(path):
    """metrics.json from train.py of the shipped model (both test sets). Explains what to do if it is missing or old."""
    if not os.path.exists(path):
        raise SystemExit(f"{path} not found. It is gitignored: run train.py first (ml/README.md, step 3).")
    with open(path, encoding="utf-8") as f:
        metrics = json.load(f)
    if "test_sets" not in metrics or "model_comparison" not in metrics:
        raise SystemExit(f"{path} is from an older train.py (one test set, no model comparison). Retrain with "
                         "--compare as in ml/README.md, step 3.")
    return metrics


def tidy(ax, value_axis="x"):
    """Recessive frame: hairline grid on the value axis only, no top/right spines."""
    for side in ("top", "right"):
        ax.spines[side].set_visible(False)
    ax.spines["left" if value_axis == "x" else "bottom"].set_color(AXIS)
    ax.spines["bottom" if value_axis == "x" else "left"].set_visible(False)
    ax.grid(axis=value_axis, color=GRID, linewidth=1, linestyle="-")
    ax.set_axisbelow(True)
    ax.tick_params(length=0)


def percent(axis):
    axis.set_major_formatter(FuncFormatter(lambda v, _: f"{v:.0%}"))


def save(fig, out_dir, name):
    os.makedirs(out_dir, exist_ok=True)
    for ext in ("png", "svg"):
        fig.savefig(os.path.join(out_dir, f"{name}.{ext}"), dpi=200, bbox_inches="tight", facecolor=SURFACE)
    plt.close(fig)
    print(f"wrote {os.path.join(out_dir, name)}.png and .svg")


def test_set_title(metrics, year):
    return f"{year} test set (n = {metrics['test_sets'][year]['metrics']['n']:,})"
