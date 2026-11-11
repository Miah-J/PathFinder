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

## 11 Nov 2026 - shipped model on the 2026 survey (forward test, nothing trained)
```
python evaluate.py --model models/pathfinder_model.joblib --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv --sets test 2026 thinned slices --name shipped-2026
```
2026 file SHA-256 ad520b4d...15fc2c. Report: `reports/shipped-2026.json`. The 2025 and 2024 test, thinned and slice
results equal `reports/shipped.json` exactly, so the 2026 loader leaves the earlier years alone.

| 2026 rows | n | Accuracy (95% interval) | Macro F1 (95% interval) | Top-3 (95% interval) | ECE | Baseline |
|---|---|---|---|---|---|---|
| Asked at least one technology question | 10,360 | 0.7155 (0.7072-0.7240) | 0.5348 (0.5194-0.5489) | 0.9528 (0.9488-0.9567) | 0.0689 | 0.6785 |
| All usable rows | 16,954 | 0.6529 (0.6457-0.6601) | 0.4291 (0.4162-0.4412) | 0.9117 (0.9073-0.9158) | 0.1214 | 0.6752 |

Years bands (n / accuracy / top-3 / band baseline):
| Band | Asked at least one | All usable |
|---|---|---|
| 0-2 | 139 / 0.5827 / 0.9137 / 0.6187 | 312 / 0.4006 / 0.8494 / 0.5897 |
| 3-5 | 778 / 0.7095 / 0.9422 / 0.6787 | 1,623 / 0.4510 / 0.9063 / 0.6845 |
| 6-10 | 2,142 / 0.7180 / 0.9486 / 0.6816 | 3,909 / 0.6557 / 0.8928 / 0.6823 |
| 11+ | 7,301 / 0.7180 / 0.9559 / 0.6787 | 11,110 / 0.6885 / 0.9209 / 0.6738 |
Kenya: 30 headline rows (0.7333, baseline 0.8000), 47 usable rows (0.7021, baseline 0.7447).
