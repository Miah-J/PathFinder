# Deliverable 3 figures

Charts of the deployed model's results, made from `ml/metrics.json`. They carry factual titles only; the slide and report
text is the team's to write.

| File in `out/` | Shows |
|---|---|
| `model_comparison_accuracy` | Accuracy of the five models on the 2025 and 2024 test sets, each against "always Web Developer" |
| `model_comparison_macro_f1` | Macro F1, same models, against the same always-Web-Developer predictor |
| `model_comparison_top3` | Top-3 accuracy, against "always list the three largest families" |
| `experience_bands` | Deployed model's accuracy and top-3 by years of coding, with each band's own baseline and row count |
| `per_family_f1` | Deployed model's F1 per family on both test sets, with test rows per family |
| `per_family.csv` | Precision, recall, F1 and test rows per family, for the Phase 2 joint display (`docs/evaluation/`) |

Each figure is saved as PNG (200 dpi) and SVG (text kept as text, so it can be edited in slides).

## Run
`metrics.json` is gitignored: it comes from training (`ml/README.md`, step 3, with `--compare` for the model
comparison). From `ml/`, in the ML environment:
```bash
python -m pip install -r figures/requirements.txt
python figures/make_all.py
```
Each script also runs on its own, and all take `--metrics PATH` and `--out DIR`. The plotting packages are kept out of
`ml/requirements.txt` on purpose: the Azure server installs that file and does not need them.

The committed figures were made on 13 Oct 2026 from the reference run, model `2026-10-13-hgb-sqrt-2023-25-allq`
(seed 42). After a retrain, run `make_all.py` again so the figures match the new numbers.

Colours: blue is the 2025 test set and orange the 2024 test set throughout; baselines are grey. The pair was checked
for colour-blind separation and contrast on the chart background, and every value is printed next to its bar.
