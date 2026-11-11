# Experiment log

Every look at a test set is a gate run and is logged here: date, command, numbers. Full output of each run is in
`reports/<name>.json`. Cells are accuracy / macro F1 / top-3 unless a column says otherwise.

## 11 Nov 2026 - shipped model through evaluate.py (reference run)
```
python evaluate.py --model models/pathfinder_model.joblib --recipe shipped --data-dir <survey folder> --name shipped
```
Model `2026-10-13-hgb-sqrt-2023-25-allq`, survey files checked against the bundle's SHA-256. Report:
`reports/shipped.json`. Nothing was trained except the five cross-fit models for the early-career set.

Full profiles (equal to `train_report.txt`):
| Test set | n | Accuracy | Macro F1 | Top-3 | ECE | Majority baseline |
|---|---|---|---|---|---|---|
| 2025 | 6,032 | 0.7260 | 0.4995 | 0.9372 | 0.1191 | 0.6890 |
| 2024 | 8,752 | 0.7828 | 0.6154 | 0.9738 | 0.0526 | 0.7207 |

Short profiles (test rows cut to at most k ticked skills, drawn once from default_rng(42)):
| At most k | Mode | 2025 | 2024 |
|---|---|---|---|
| 3 | random | 0.6426 / 0.3308 / 0.9048 | 0.6709 / 0.4097 / 0.9376 |
| 3 | popular | 0.6902 / 0.3175 / 0.8939 | 0.7420 / 0.3360 / 0.9153 |
| 5 | random | 0.6605 / 0.3848 / 0.9080 | 0.6869 / 0.4564 / 0.9478 |
| 5 | popular | 0.6807 / 0.3548 / 0.9022 | 0.7593 / 0.4214 / 0.9296 |
| 8 | random | 0.6789 / 0.4252 / 0.9206 | 0.7090 / 0.4958 / 0.9556 |
| 8 | popular | 0.7117 / 0.4064 / 0.9101 | 0.7731 / 0.4992 / 0.9465 |
| 12 | random | 0.7024 / 0.4589 / 0.9282 | 0.7372 / 0.5452 / 0.9638 |
| 12 | popular | 0.7248 / 0.4486 / 0.9209 | 0.7847 / 0.5642 / 0.9580 |
| all | full | 0.7260 / 0.4995 / 0.9372 | 0.7828 / 0.6154 / 0.9738 |

Early career (training rows with at most 2 years of coding, 5-fold out-of-fold predictions, StratifiedKFold seed 42):
| Rows | n | Accuracy (95% interval) | Macro F1 (95% interval) | Top-3 (95% interval) | Baseline |
|---|---|---|---|---|---|
| All years | 3,461 | 0.7613 (0.7469-0.7746) | 0.5085 (0.4801-0.5347) | 0.9327 (0.9246-0.9405) | 0.7145 |
| 2025 | 531 | 0.6384 | 0.3503 | 0.8795 | 0.6196 |
| 2024 | 1,073 | 0.7512 | 0.4907 | 0.9199 | 0.7111 |
| 2023 | 1,857 | 0.8024 | 0.5643 | 0.9553 | 0.7437 |
All 120,450 training rows out of fold: 0.7811 / 0.6078 / 0.9696.

Slices of the test rows, 2025 + 2024 together (per-year rows in the report):
| Slice | n | Accuracy | Macro F1 | Top-3 | Baseline |
|---|---|---|---|---|---|
| Kenya | 52 | 0.7115 | 0.3870 | 0.9423 | 0.6923 |
| Africa | 420 | 0.7619 | 0.4738 | 0.9524 | 0.7381 |
Kenya 2025 has 20 rows (n only); education levels are in the report.
