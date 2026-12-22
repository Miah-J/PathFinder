# Experiment log

Every look at a test set is a gate run and is logged here: date, command, numbers. Full output of each run is in
`reports/<name>.json`. Cells are accuracy / macro F1 / top-3 unless a column says otherwise.

**Environment (11 Nov 2026).** `evaluate.py` runs on `ml/.venv` (Python 3.12, scikit-learn 1.9.1, pandas 3.0.6,
numpy 2.5.4, joblib 1.6.0). That venv has no pytest, so the unit tests ran with
`D:\Projects\PathFinder-worktrees\model-integration\ml\.venv\Scripts\python.exe` (pytest 9.1.1), which has the same
scikit-learn, pandas, numpy and joblib versions. Nothing was installed.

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
| 2025 | 531 | 0.6384 (0.5951-0.6780) | 0.3503 (0.2918-0.4019) | 0.8795 (0.8512-0.9040) | 0.6196 |
| 2024 | 1,073 | 0.7512 (0.7260-0.7773) | 0.4907 (0.4421-0.5341) | 0.9199 (0.9031-0.9357) | 0.7111 |
| 2023 | 1,857 | 0.8024 (0.7851-0.8201) | 0.5643 (0.5218-0.6042) | 0.9553 (0.9456-0.9645) | 0.7437 |
| Pooled, mostly 2023 rows (54%) | 3,461 | 0.7613 (0.7469-0.7746) | 0.5085 (0.4801-0.5347) | 0.9327 (0.9246-0.9405) | 0.7145 |
Lead with the per-year rows; the pooled figure is never quoted alone. All 120,450 training rows out of fold:
0.7811 / 0.6078 / 0.9696.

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

Early career (0 to 2 years of coding), scored directly (2026 rows are unseen):
| 2026 rows | n | Accuracy (95% interval) | Macro F1 (95% interval) | Top-3 (95% interval) | Baseline |
|---|---|---|---|---|---|
| Asked at least one | 139 | 0.5827 (0.5036-0.6619) | 0.3970 (0.3002-0.4820) | 0.9137 (0.8633-0.9568) | 0.6187 |
| All usable | 312 | 0.4006 (0.3462-0.4551) | 0.2734 (0.2071-0.3330) | 0.8494 (0.8109-0.8878) | 0.5897 |

Model options per question (2026 offered / missing for every 2026 row): languages 55 (47 / 8), databases 38
(30 / 8), platforms 83 (48 / 35), web frameworks 39 (31 / 8), libraries 41 (0 / 41). 173 option names appear in the
2026 answers, 156 of them land in a model column; every name with its tick count and fate is in the report
(`sets.2026.options.fates`). The rulings (unoffered options missing; five renames for 2026 only) were fixed before
scoring. A re-run on 11 Nov with the early-career and option blocks added gave the same numbers in every other block.

Loader check: the 2023-2025 matrix built by this loader and by the one at e217697 has the same SHA-256 over columns,
values, families and years (135,234 x 266).

## 11 Nov 2026 - gate G2: no class weights, prior adjusted afterwards (PASSED)
Candidate built without touching a test set (`train.py --adjust-prior` skips them):
```
python train.py --csv <dir>/survey_results_public.csv --extra-csv <dir>/survey_2024.csv <dir>/survey_2023.csv \
    --questions all --older-weight 1.0 --weights none --adjust-prior \
    --version 2026-11-11-hgb-plain-prior-2023-25-allq --out models/candidates/hgb-plain-prior.joblib
```
Same 120,450 training rows and 266 columns as the shipped model; 76 boosting rounds. tau chosen by
`adjust.choose_tau` on 5-fold out-of-fold predictions of the training rows (StratifiedKFold seed 42), rule fixed
before looking: highest out-of-fold macro F1 among taus whose out-of-fold accuracy is within 1.5 points of tau 0.

| tau | 0.00 | 0.10 | 0.20 | 0.25 | **0.30** | 0.35 | 0.40 | 0.50 | 0.60 |
|---|---|---|---|---|---|---|---|---|---|
| OOF accuracy | 0.8066 | 0.8059 | 0.8038 | 0.8015 | **0.7984** | 0.7951 | 0.7908 | 0.7789 | 0.7638 |
| OOF macro F1 | 0.5880 | 0.5978 | 0.6061 | 0.6082 | **0.6092** | 0.6089 | 0.6086 | 0.6025 | 0.5942 |
Chosen tau 0.30 (every tau up to 0.45 was inside the accuracy slack). Stored in the bundle as `prior_adjust` with
the training prior.

Gate run (one look at the test sets):
```
python evaluate.py --model models/candidates/hgb-plain-prior.joblib --recipe plain \
    --against models/pathfinder_model.joblib --data-dir <survey folder> \
    --sets test thinned early_career slices --name gate-g2-plain-prior
```
Report: `reports/gate-g2-plain-prior.json`.

| Test set | n | Shipped (sqrt weights) | Candidate (plain, tau 0.30) | ECE shipped / candidate |
|---|---|---|---|---|
| 2025 | 6,032 | 0.7260 / 0.4995 / 0.9372 | 0.7434 / 0.4888 / 0.9436 | 0.1191 / 0.0777 |
| 2024 | 8,752 | 0.7828 / 0.6154 / 0.9738 | 0.8015 / 0.6184 / 0.9751 | 0.0526 / 0.0363 |

Paired bootstrap, candidate minus shipped (2,000 resamples of the same rows, seed 42; 95% interval):
| Test set | Accuracy | Macro F1 | Top-3 |
|---|---|---|---|
| 2025 | +0.0174 (+0.0114 to +0.0230) | -0.0107 (-0.0261 to +0.0032) | +0.0065 (+0.0025 to +0.0104) |
| 2024 | +0.0187 (+0.0138 to +0.0240) | +0.0031 (-0.0079 to +0.0148) | +0.0013 (-0.0008 to +0.0033) |

G2: accuracy interval above 0 on both sets (yes); macro F1 interval not wholly below 0 (yes, both include 0);
top-3 not lower by more than 0.2 points (it is higher on both). **Passed.**
Read with care: on 2025 the macro F1 point estimate is lower (-0.011, inside the noise), and Game/Graphics F1 on the
2025 rows falls 0.272 to 0.216 (90 rows). Per-family F1, 2025 shipped / candidate: Web 0.836 / 0.848, Mobile 0.575 /
0.588, Systems 0.470 / 0.470, Data/AI 0.458 / 0.449, DevOps 0.386 / 0.363, Game 0.272 / 0.216. Log loss falls on both
sets (2025 0.8713 to 0.7977, 2024 0.6361 to 0.5916).

Short profiles, candidate (acc / macro F1 / top-3; same draws as the shipped table above):
| At most k | Mode | 2025 | 2024 |
|---|---|---|---|
| 3 | random | 0.6829 / 0.3327 / 0.9105 | 0.7035 / 0.3835 / 0.9370 |
| 3 | popular | 0.7037 / 0.3025 / 0.8956 | 0.7450 / 0.2976 / 0.9138 |
| 5 | random | 0.6902 / 0.3806 / 0.9166 | 0.7254 / 0.4522 / 0.9487 |
| 5 | popular | 0.7105 / 0.3484 / 0.9063 | 0.7625 / 0.3889 / 0.9272 |
| 8 | random | 0.7081 / 0.4231 / 0.9290 | 0.7437 / 0.5042 / 0.9548 |
| 8 | popular | 0.7275 / 0.3919 / 0.9150 | 0.7772 / 0.4768 / 0.9436 |
| 12 | random | 0.7256 / 0.4534 / 0.9360 | 0.7687 / 0.5535 / 0.9656 |
| 12 | popular | 0.7369 / 0.4321 / 0.9247 | 0.7943 / 0.5561 / 0.9560 |
| all | full | 0.7434 / 0.4888 / 0.9436 | 0.8015 / 0.6184 / 0.9751 |
Accuracy is higher than the shipped model's in every cell; macro F1 is lower in most popular-mode cells (for
example k 3 popular 2024: 0.2976 against 0.3360).

Early career, candidate (training rows with at most 2 years of coding, out of fold, each fold model adjusted with the
bundle's tau 0.30 and prior):
| Rows | n | Accuracy (95% interval) | Macro F1 (95% interval) | Top-3 (95% interval) | Baseline | Shipped acc / F1 / top-3 |
|---|---|---|---|---|---|---|
| 2025 | 531 | 0.6554 (0.6139-0.6949) | 0.3574 (0.2880-0.4192) | 0.8870 (0.8606-0.9115) | 0.6196 | 0.6384 / 0.3503 / 0.8795 |
| 2024 | 1,073 | 0.7726 (0.7483-0.7978) | 0.5002 (0.4507-0.5439) | 0.9143 (0.8975-0.9301) | 0.7111 | 0.7512 / 0.4907 / 0.9199 |
| 2023 | 1,857 | 0.8271 (0.8104-0.8438) | 0.5973 (0.5534-0.6381) | 0.9564 (0.9472-0.9650) | 0.7437 | 0.8024 / 0.5643 / 0.9553 |
| Pooled, mostly 2023 rows (54%) | 3,461 | 0.7839 (0.7697-0.7969) | 0.5300 (0.4984-0.5576) | 0.9327 (0.9243-0.9408) | 0.7145 | 0.7613 / 0.5085 / 0.9327 |
All 120,450 training rows out of fold: 0.7984 / 0.6092 / 0.9709 (shipped 0.7811 / 0.6078 / 0.9696). These rows also
chose tau, so they are not an independent check.

Slices, 2025 + 2024 test rows: Kenya n 52 (2025: 20, n only), 0.7500 / 0.3484 / 0.9231, baseline 0.6923; Africa
n 420, 0.7833 / 0.5128 / 0.9548, baseline 0.7381. Education levels: in the report.

## 11 Nov 2026 - gate M10: the G2 candidate's recipe trained with 2026 (ADOPTED)
Decided by the user on 11 Nov ("Also train with 2026 data now"); rulings set by the controller before any 2026 row
was trained on. The 2026 usable rows (16,954) get their own stratified 80/20 split on family, seed 42: 13,563 train,
3,391 test (2,085 of them asked at least one technology question). 2026 rows keep their skipped sections missing, and
model options 2026 did not offer stay missing for 2026 rows. Same 266 columns as the G2 candidate (no 2026-only
options). The 2025 and 2024 test rows are unchanged (SHA-256 over their ResponseIds checked before and after:
2025 bdd1852d..., 2024 f02fa4cf...).
```
python experiments/train_with_2026.py --base models/candidates/hgb-plain-prior.joblib --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv --version 2026-11-11-hgb-plain-prior-2023-26-allq \
    --out models/candidates/hgb-plain-prior-2026.joblib --name gate-m10-with-2026
```
Report: `reports/gate-m10-with-2026.json`. Run twice: the first run had a row-order bug in the "asked at least one"
2026 block only (the 2026 test rows were sorted in one place and not in another). Fixed (`np.sort` once after the
split) and re-run with the same command; every other number came out identical, and nothing was retuned.

**Forward number first** (G2 candidate, trained on 2023 to 2025, on the 2026 test share; baseline = Web Developer):
| 2026 test rows | n | Accuracy (95% interval) | Macro F1 (95% interval) | Top-3 (95% interval) | Baseline |
|---|---|---|---|---|---|
| All usable | 3,391 | 0.7157 (0.7007-0.7311) | 0.4265 (0.4006-0.4505) | 0.9171 (0.9080-0.9266) | 0.6753 |
| Asked at least one | 2,085 | 0.7429 (0.7242-0.7621) | 0.5309 (0.5003-0.5597) | 0.9472 (0.9372-0.9568) | 0.6772 |

tau chosen again out of fold over the 134,013 new training rows, same rule: **0.30** (OOF accuracy 0.7912 against
0.7982 at tau 0; OOF macro F1 0.5946, the highest; 0.35 gives 0.5945).

Gate (with-2026 model minus the G2 candidate, paired bootstrap, 2,000 resamples, seed 42):
| Test set | n | G2 candidate | With 2026 | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|---|
| 2025 | 6,032 | 0.7434 / 0.4888 / 0.9436 | 0.7455 / 0.5010 / 0.9423 | +0.0022 (-0.0025 to +0.0066) | +0.0122 (-0.0009 to +0.0271) | -0.0013 (-0.0045 to +0.0018) |
| 2024 | 8,752 | 0.8015 / 0.6184 / 0.9751 | 0.8019 / 0.6195 / 0.9761 | +0.0003 (-0.0037 to +0.0045) | +0.0011 (-0.0086 to +0.0101) | +0.0010 (-0.0007 to +0.0029) |
| 2026 all usable | 3,391 | 0.7157 / 0.4265 / 0.9171 | 0.7198 / 0.4587 / 0.9242 | +0.0041 (-0.0035 to +0.0124) | +0.0322 (+0.0133 to +0.0535) | +0.0071 (+0.0009 to +0.0127) |
| 2026 asked at least one | 2,085 | 0.7429 / 0.5309 / 0.9472 | 0.7516 / 0.5668 / 0.9549 | +0.0086 (-0.0029 to +0.0206) | +0.0359 (+0.0106 to +0.0603) | +0.0077 (+0.0014 to +0.0144) |
With-2026 intervals: 2025 accuracy 0.7346-0.7568, macro F1 0.4787-0.5227; 2024 0.7930-0.8103, 0.5992-0.6375;
2026 all usable 0.7045-0.7352, 0.4293-0.4863.
Gate: on 2025 and 2024 no accuracy or macro F1 interval lies wholly below 0. **Adopted** as the next candidate. On
2025 and 2024 the change is inside the noise; on the 2026 hold-out macro F1 and top-3 rise beyond it.

F1 per family, G2 candidate / with 2026 (test rows per family in brackets):
| Family | 2025 | 2024 | 2026 all usable | 2026 asked |
|---|---|---|---|---|
| Web Developer | 0.848 / 0.848 (4,156) | 0.886 / 0.885 (6,308) | 0.829 / 0.831 (2,290) | 0.848 / 0.852 |
| Systems/Embedded | 0.470 / 0.483 (639) | 0.537 / 0.546 (863) | 0.409 / 0.439 (381) | 0.516 / 0.539 |
| Data/AI | 0.449 / 0.460 (474) | 0.643 / 0.645 (533) | 0.385 / 0.407 (287) | 0.536 / 0.562 |
| DevOps/Cloud | 0.363 / 0.356 (395) | 0.448 / 0.445 (503) | 0.362 / 0.364 (233) | 0.484 / 0.483 |
| Mobile Developer | 0.588 / 0.591 (278) | 0.688 / 0.697 (404) | 0.477 / 0.447 (137) | 0.675 / 0.632 |
| Game/Graphics | 0.216 / 0.268 (90) | 0.509 / 0.498 (141) | 0.098 / 0.265 (63) | 0.127 / 0.333 |
Game/Graphics on 2025 rows recovers most of what G2 lost (shipped 0.272); on 2026 rows the G2 candidate barely finds
the family (0.098) and the with-2026 model does (0.265). Mobile drops on 2026 rows (137 rows). Small n everywhere
outside Web.

## 11 Nov 2026 - the 2026 split moves into train.load_dataset (reproduction, no new model)
`load_dataset(..., csv_2026=PATH)` (and `train.py --csv-2026`) now adds the 2026 rows the way
`experiments/train_with_2026.py` did: encoded with the 2023-2025 columns and blank-years median, skipped sections
missing, 80/20 stratified on family (seed 42), both parts in file order, appended after the earlier years.
`evaluate.py --model` reloads a bundle that trains on 2026 when given `--csv-2026`, and then scores its held-out
rows as the test sets "2026" and "2026_asked" (the 2026 forward set is not run for such a model).
```
python evaluate.py --model models/candidates/hgb-plain-prior-2026.joblib \
    --against models/candidates/hgb-plain-prior.joblib --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv --sets test --name repro-m10
```
Every accuracy, macro F1, top-3, log loss and ECE on 2025, 2024, 2026 and 2026_asked, and every paired difference
and interval, equals `reports/gate-m10-with-2026.json` exactly (checked in Python, not by eye). The shipped model
through `evaluate.py --sets test` still gives 0.7260 / 0.4995 / 0.9372 and 0.7828 / 0.6154 / 0.9738, equal to
`reports/shipped.json`.

## 11 Nov 2026 - gate G3a: counts per question (FAILED, not adopted)
Base: `hgb-plain-prior-2026.joblib` (2023 to 2026, plain, tau 0.30). Candidate: the same recipe plus
`n_<question>` for the five have questions and `n_all` (ticks over the model's own options; missing where the
question was not asked, per year and per 2026 respondent; thinned test rows get their own counts). 272 columns.
```
python train.py --csv <dir>/survey_results_public.csv --extra-csv <dir>/survey_2024.csv <dir>/survey_2023.csv \
    --csv-2026 <path>/survey_2026.csv --questions all --older-weight 1.0 --weights none --adjust-prior --counts \
    --version 2026-11-11-hgb-plain-prior-2023-26-allq-counts --out models/candidates/hgb-plain-prior-2026-counts.joblib
python evaluate.py --model models/candidates/hgb-plain-prior-2026-counts.joblib --recipe plain \
    --against models/candidates/hgb-plain-prior-2026.joblib --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv \
    --sets test thinned early_career slices --name gate-g3a-counts
```
tau chosen out of fold: 0.35 (OOF accuracy 0.7875, macro F1 0.5948; tau 0 0.7987 / 0.5705).
Rule (fixed before the run): adopt if out-of-fold log loss falls and no test-set accuracy, macro F1 or top-3 on 2025
or 2024 drops by more than 0.2 points (point difference); 2026 reported, not gated.

| Set | Base | Counts | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|
| 2025 | 0.7455 / 0.5010 / 0.9423 | 0.7435 / 0.5020 / 0.9423 | -0.0020 (-0.0076 to +0.0031) | +0.0010 (-0.0168 to +0.0175) | +0.0000 (-0.0031 to +0.0031) |
| 2024 | 0.8019 / 0.6195 / 0.9761 | 0.8028 / 0.6231 / 0.9752 | +0.0009 (-0.0041 to +0.0056) | +0.0035 (-0.0085 to +0.0156) | -0.0009 (-0.0027 to +0.0010) |
| 2026 | 0.7198 / 0.4587 / 0.9242 | 0.7163 / 0.4649 / 0.9266 | -0.0035 (-0.0109 to +0.0038) | +0.0062 (-0.0074 to +0.0200) | +0.0024 (-0.0027 to +0.0071) |
| 2026 asked | 0.7516 / 0.5668 / 0.9549 | 0.7501 / 0.5722 / 0.9564 | -0.0014 (-0.0120 to +0.0096) | +0.0054 (-0.0127 to +0.0238) | +0.0014 (-0.0048 to +0.0077) |
Out-of-fold log loss over the 134,013 training rows, each model at its own tau: base 0.6367, counts **0.6476 (rises)**.
Test-set drops are all within 0.2 points (largest: 2025 accuracy -0.199 points).
**G3a failed** on log loss. The counts candidate bundle was not kept.

Early career, counts minus base (out of fold, same folds; accuracy): 2026 n 243 +0.0041 (-0.0288 to +0.0370),
2025 n 531 -0.0019 (-0.0188 to +0.0151), 2024 n 1,073 -0.0028, 2023 n 1,857 -0.0022, pooled n 3,704 -0.0019
(-0.0086 to +0.0049). Short profiles and slices: `reports/gate-g3a-counts.json`.

## 12 Nov 2026 - gate G3b: "want to work with" questions (FAILED, not adopted)
Base as for G3a. Candidate: the base recipe plus the want questions every year asked (languages, databases,
platforms with 2023-24 tools folded in, web frameworks) and libraries for 2023-24; 2026 columns and options renamed
as for the have questions; a 2026 want section is asked of a respondent who answered it or whose chooser names the
section (the have masking unchanged). 522 columns (256 want options kept by the 50-tick rule).
```
python train.py ... --csv-2026 <path>/survey_2026.csv --weights none --adjust-prior --wants \
    --version 2026-11-11-hgb-plain-prior-2023-26-allq-wants --out models/candidates/hgb-plain-prior-2026-wants.joblib
python evaluate.py --model models/candidates/hgb-plain-prior-2026-wants.joblib --recipe plain \
    --against models/candidates/hgb-plain-prior-2026.joblib --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv \
    --sets test thinned early_career slices --name gate-g3b-wants
```
tau chosen out of fold: 0.40 (OOF accuracy 0.7889, macro F1 0.6056; tau 0 0.8022 / 0.5803).
Rule (fixed before the run): adopt if, on both 2025 and 2024, the point gain is at least +0.5 points of accuracy or
+0.01 macro F1; and pooled early-career out-of-fold accuracy (all training years, same folds) is not lower; and the
2025 early-career paired accuracy interval does not lie wholly below 0.

| Set | Base | Wants | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|
| 2025 | 0.7455 / 0.5010 / 0.9423 | 0.7455 / 0.5106 / 0.9460 | +0.0000 (-0.0055 to +0.0060) | +0.0096 (-0.0066 to +0.0260) | +0.0036 (+0.0002 to +0.0071) |
| 2024 | 0.8019 / 0.6195 / 0.9761 | 0.7999 / 0.6311 / 0.9761 | -0.0019 (-0.0071 to +0.0030) | +0.0116 (+0.0001 to +0.0232) | +0.0000 (-0.0022 to +0.0023) |
| 2026 | 0.7198 / 0.4587 / 0.9242 | 0.7172 / 0.4727 / 0.9295 | -0.0027 (-0.0106 to +0.0050) | +0.0140 (-0.0037 to +0.0306) | +0.0053 (+0.0003 to +0.0106) |
| 2026 asked | 0.7516 / 0.5668 / 0.9549 | 0.7496 / 0.5778 / 0.9592 | -0.0019 (-0.0139 to +0.0096) | +0.0109 (-0.0113 to +0.0340) | +0.0043 (-0.0024 to +0.0110) |

Early career, wants minus base (out of fold, same folds):
| Rows | n | Accuracy (95% interval) | Macro F1 (95% interval) |
|---|---|---|---|
| 2026 | 243 | -0.0206 (-0.0536 to +0.0123) | +0.0239 (-0.0287 to +0.0787) |
| 2025 | 531 | -0.0075 (-0.0264 to +0.0132) | +0.0086 (-0.0413 to +0.0642) |
| 2024 | 1,073 | -0.0186 (-0.0345 to -0.0028) | -0.0042 (-0.0372 to +0.0311) |
| 2023 | 1,857 | +0.0005 (-0.0097 to +0.0113) | +0.0186 (-0.0144 to +0.0515) |
| Pooled | 3,704 | -0.0076 (-0.0154 to +0.0000) | +0.0052 (-0.0151 to +0.0255) |
Out-of-fold log loss: base 0.6367, wants 0.6481.

Verdict: 2025 gain +0.0000 accuracy and +0.0096 macro F1 (below both bars); 2024 passes (+0.0116 macro F1);
pooled early-career accuracy falls (-0.0076); the 2025 early-career interval includes 0. **G3b failed** on two of
three conditions. The wants candidate bundle was not kept. Per-family F1 on 2025 rows rises for the small families
(Data/AI 0.460 to 0.498, DevOps 0.356 to 0.399, Mobile 0.591 to 0.598); on 2024, DevOps 0.445 to 0.492.

Short profiles (acc / macro F1 / top-3), base from a reporting run (`reports/base-2026-thinned.json`, not a gate):
| At most k | Mode | 2025 base | 2025 wants | 2024 base | 2024 wants |
|---|---|---|---|---|---|
| 3 | random | 0.6805 / 0.3297 / 0.9100 | 0.7071 / 0.4086 / 0.9310 | 0.7029 / 0.3835 / 0.9397 | 0.7611 / 0.5114 / 0.9649 |
| 3 | popular | 0.7067 / 0.3113 / 0.8987 | 0.7225 / 0.3660 / 0.9267 | 0.7463 / 0.3011 / 0.9154 | 0.7828 / 0.4533 / 0.9557 |
| 5 | random | 0.6916 / 0.3900 / 0.9151 | 0.7135 / 0.4329 / 0.9312 | 0.7251 / 0.4571 / 0.9487 | 0.7690 / 0.5459 / 0.9673 |
| 8 | random | 0.7092 / 0.4330 / 0.9285 | 0.7268 / 0.4737 / 0.9368 | 0.7422 / 0.5080 / 0.9549 | 0.7756 / 0.5744 / 0.9690 |
| 12 | random | 0.7261 / 0.4621 / 0.9348 | 0.7344 / 0.4853 / 0.9398 | 0.7673 / 0.5529 / 0.9646 | 0.7844 / 0.5977 / 0.9735 |
Read with care: thinning cuts only the have answers and leaves every want answer in place, so these rows are
"few skills, full wants". A student with few skills may also tick few wants; this was not tested.

## 12 Nov 2026 - gate G4: thinned training copies for short profiles (PASSED)
Base: `hgb-plain-prior-2026.joblib`. Candidate: the same recipe with `--thin-copies 1`. Each training row gets
one copy that keeps at most k of its ticked have-skills, k uniform from 3 to 15 per row. A random half of the rows
keep k at random and the other half keep their most common skills, by tick counts of the fit's own rows. Copies are
made inside every fit, so inside each cross-fit fold from that fold's rows only (tested). Labels and weights are
copied. tau is chosen on out-of-fold predictions of the original rows: **0.30** (OOF 0.7898 / 0.5932).
```
python train.py ... --csv-2026 <path>/survey_2026.csv --weights none --adjust-prior --thin-copies 1 \
    --version 2026-11-12-hgb-plain-prior-2023-26-allq-thin1 --out models/candidates/hgb-plain-prior-2026-thin1.joblib
python evaluate.py --model models/candidates/hgb-plain-prior-2026-thin1.joblib --recipe bundle \
    --against models/candidates/hgb-plain-prior-2026.joblib --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv \
    --sets test thinned early_career slices skills --name gate-g4-thin1
```
Base short-profile figures: `reports/base-2026-thinned.json`, the same thinned rows; it was re-run on 12 Nov with
the new code and equals itself exactly.
Rule (fixed before the run):
- adopt if macro F1 on the 12 short sets (k 3, 5, 8 x random, popular x 2025, 2024) rises by at least 0.015 on
  average (point differences);
- and full-profile accuracy falls by no more than 0.5 points on 2025 and on 2024.
- 2026 is reported, not gated.

Short sets, base -> candidate (accuracy / macro F1):
| k | Mode | 2025 | 2024 |
|---|---|---|---|
| 3 | random | 0.6805 / 0.3297 -> 0.6981 / 0.3494 | 0.7029 / 0.3835 -> 0.7277 / 0.4165 |
| 3 | popular | 0.7067 / 0.3113 -> 0.7109 / 0.3094 | 0.7463 / 0.3011 -> 0.7494 / 0.3341 |
| 5 | random | 0.6916 / 0.3900 -> 0.7077 / 0.4009 | 0.7251 / 0.4571 -> 0.7457 / 0.4872 |
| 5 | popular | 0.7125 / 0.3563 -> 0.7198 / 0.3668 | 0.7613 / 0.3791 -> 0.7647 / 0.4254 |
| 8 | random | 0.7092 / 0.4330 -> 0.7182 / 0.4430 | 0.7422 / 0.5080 -> 0.7593 / 0.5252 |
| 8 | popular | 0.7291 / 0.4012 -> 0.7301 / 0.4130 | 0.7764 / 0.4803 -> 0.7769 / 0.5067 |
| 12 | random | 0.7261 / 0.4621 -> 0.7308 / 0.4642 | 0.7673 / 0.5529 -> 0.7775 / 0.5698 |
| 12 | popular | 0.7389 / 0.4424 -> 0.7379 / 0.4497 | 0.7924 / 0.5531 -> 0.7960 / 0.5740 |
Mean change over the 12 k<=8 sets: macro F1 **+0.0206**, accuracy +0.0104.

Full profiles, paired (candidate minus base):
| Set | Base | Candidate | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|
| 2025 | 0.7455 / 0.5010 / 0.9423 | 0.7415 / 0.4914 / 0.9425 | -0.0040 (-0.0088 to +0.0008) | -0.0096 (-0.0282 to +0.0078) | +0.0002 (-0.0030 to +0.0036) |
| 2024 | 0.8019 / 0.6195 / 0.9761 | 0.8012 / 0.6191 / 0.9763 | -0.0007 (-0.0051 to +0.0034) | -0.0004 (-0.0117 to +0.0108) | +0.0002 (-0.0019 to +0.0025) |
| 2026 | 0.7198 / 0.4587 / 0.9242 | 0.7175 / 0.4589 / 0.9316 | -0.0024 (-0.0083 to +0.0041) | +0.0002 (-0.0148 to +0.0150) | +0.0074 (+0.0024 to +0.0127) |
| 2026 asked | 0.7516 / 0.5668 / 0.9549 | 0.7458 / 0.5649 / 0.9592 | -0.0058 (-0.0163 to +0.0043) | -0.0020 (-0.0222 to +0.0184) | +0.0043 (-0.0019 to +0.0110) |
**G4 passed:** short-set macro F1 +0.0206 on average (at least 0.015), and full-profile accuracy falls -0.40 points
on 2025 and -0.07 on 2024 (each within 0.5). The candidate is kept as the G4 winner. Out-of-fold log loss: base
0.6367, candidate 0.6402. The 100-round cap was hit (noted for M6).

Early career, candidate minus base (out of fold, same folds; accuracy): 2026 n 243 -0.0123 (-0.0453 to +0.0206);
2025 n 531 +0.0056 (-0.0113 to +0.0226); 2024 n 1,073 -0.0075 (-0.0214 to +0.0065); 2023 n 1,857 +0.0043;
pooled n 3,704 +0.0000 (-0.0073 to +0.0070). Candidate early career: 2025 0.6704 (0.6309-0.7062), baseline 0.6196.

short_profile_table, the G4 winner (test rows by how many model skills they ticked; n / accuracy / top-3 / baseline):
| Skills | 2025 | 2024 | 2026 asked |
|---|---|---|---|
| 0-2 (app needs 3) | 1,718 / 0.675 / 0.878 / 0.661 | 351 / 0.704 / 0.892 / 0.613 | 109 / 0.578 / 0.890 / 0.532 |
| 3 | 87 / 0.701 / 0.943 / 0.310 | 99 / 0.778 / 0.980 / 0.434 | 55 / 0.691 / 0.927 / 0.400 |
| 4-5 | 218 / 0.711 / 0.945 / 0.459 | 351 / 0.738 / 0.957 / 0.473 | 131 / 0.656 / 0.954 / 0.511 |
| 6-8 | 465 / 0.712 / 0.953 / 0.568 | 762 / 0.769 / 0.976 / 0.601 | 251 / 0.721 / 0.968 / 0.574 |
| 9-12 | 691 / 0.753 / 0.965 / 0.630 | 1,458 / 0.807 / 0.983 / 0.693 | 374 / 0.733 / 0.949 / 0.642 |
| 13+ | 2,853 / 0.788 / 0.974 / 0.769 | 5,731 / 0.814 / 0.981 / 0.770 | 1,165 / 0.784 / 0.969 / 0.756 |
Read with care: rows that ticked few skills are other people, not thinned copies (their family mix differs, see each
bucket's baseline). On 2025, 1,718 of 6,032 test rows tick 0-2 model options. The thinned sets above are the
second view.

## 12 Nov 2026 - gate G4b: wants on short profiles, both thinned (PASSED)
Rule set by the controller on 12 Nov, before any run. Candidate: G4's recipe (`--thin-copies 1`) plus the want
questions (as in G3b); in each training copy the want answers are also thinned, at random and independently, to at
most the same k. Test short sets: the M0 thinned sets (same have-thinned rows as G4), with each row's wants also cut
at random to at most the same k from a second default_rng(42). Compared against the G4 winner. Adopt only if all hold:
- a. on the k<=8 short sets, mean macro F1 rises by at least 0.02 and mean accuracy does not fall;
- b. full-profile accuracy on 2025 and 2024 falls by no more than 0.5 points;
- c. the 2025 early-career paired interval (out of fold) is not wholly below 0, and the pooled early-career point
  estimate falls by no more than 0.01.
The previous session ended during the first training run (4 of 5 folds, nothing saved). It was restarted from
scratch with the same command; every fit is seeded, and nothing had been scored.
```
python train.py ... --csv-2026 <path>/survey_2026.csv --weights none --adjust-prior --thin-copies 1 --wants \
    --version 2026-11-12-hgb-plain-prior-2023-26-allq-thin1-wants \
    --out models/candidates/hgb-plain-prior-2026-thin1-wants.joblib
python evaluate.py --model models/candidates/hgb-plain-prior-2026-thin1-wants.joblib --recipe bundle \
    --against models/candidates/hgb-plain-prior-2026-thin1.joblib --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv --sets test thinned early_career slices skills --name gate-g4b-thin1-wants
```
tau out of fold: 0.30 (OOF 0.7944 / 0.6043). 522 columns.

Short sets, G4 winner -> candidate (accuracy / macro F1; the candidate's rows also have thinned wants):
| k | Mode | 2025 | 2024 |
|---|---|---|---|
| 3 | random | 0.6981 / 0.3494 -> 0.7039 / 0.3827 | 0.7277 / 0.4165 -> 0.7385 / 0.4430 |
| 3 | popular | 0.7109 / 0.3094 -> 0.7187 / 0.3387 | 0.7494 / 0.3341 -> 0.7667 / 0.4177 |
| 5 | random | 0.7077 / 0.4009 -> 0.7140 / 0.4202 | 0.7457 / 0.4872 -> 0.7546 / 0.5040 |
| 5 | popular | 0.7198 / 0.3668 -> 0.7313 / 0.4055 | 0.7647 / 0.4254 -> 0.7824 / 0.5074 |
| 8 | random | 0.7182 / 0.4430 -> 0.7294 / 0.4580 | 0.7593 / 0.5252 -> 0.7734 / 0.5536 |
| 8 | popular | 0.7301 / 0.4130 -> 0.7444 / 0.4484 | 0.7769 / 0.5067 -> 0.7938 / 0.5717 |
| 12 | random | 0.7308 / 0.4642 -> 0.7387 / 0.4724 | 0.7775 / 0.5698 -> 0.7823 / 0.5798 |
| 12 | popular | 0.7379 / 0.4497 -> 0.7525 / 0.4818 | 0.7960 / 0.5740 -> 0.8020 / 0.5946 |
a. Mean over the 12 k<=8 sets: macro F1 **+0.0395**, accuracy **+0.0119**. Holds.

Full profiles, paired (candidate minus G4 winner):
| Set | G4 winner | Candidate | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|
| 2025 | 0.7415 / 0.4914 / 0.9425 | 0.7541 / 0.5098 / 0.9465 | +0.0126 (+0.0070 to +0.0184) | +0.0183 (+0.0018 to +0.0352) | +0.0040 (+0.0005 to +0.0073) |
| 2024 | 0.8012 / 0.6191 / 0.9763 | 0.8038 / 0.6278 / 0.9767 | +0.0026 (-0.0029 to +0.0079) | +0.0087 (-0.0047 to +0.0216) | +0.0003 (-0.0019 to +0.0027) |
| 2026 | 0.7175 / 0.4589 / 0.9316 | 0.7222 / 0.4571 / 0.9304 | +0.0047 (-0.0024 to +0.0118) | -0.0017 (-0.0189 to +0.0154) | -0.0012 (-0.0056 to +0.0029) |
| 2026 asked | 0.7458 / 0.5649 / 0.9592 | 0.7544 / 0.5641 / 0.9597 | +0.0086 (-0.0029 to +0.0201) | -0.0007 (-0.0234 to +0.0207) | +0.0005 (-0.0058 to +0.0072) |
b. Full-profile accuracy rises on both sets. Holds.

Early career, candidate minus G4 winner (out of fold, same folds):
| Rows | n | Candidate accuracy (95% interval) | Paired accuracy | Paired macro F1 |
|---|---|---|---|---|
| 2026 | 243 | 0.5926 (0.5309-0.6543) | +0.0165 (-0.0247 to +0.0535) | +0.0130 (-0.0618 to +0.0841) |
| 2025 | 531 | 0.6629 (0.6234-0.7006) | -0.0075 (-0.0301 to +0.0151) | -0.0221 (-0.0636 to +0.0162) |
| 2024 | 1,073 | 0.7819 (0.7577-0.8062) | +0.0103 (-0.0056 to +0.0261) | +0.0288 (-0.0121 to +0.0677) |
| 2023 | 1,857 | 0.8207 (0.8045-0.8384) | -0.0059 (-0.0183 to +0.0059) | +0.0016 (-0.0301 to +0.0305) |
| Pooled | 3,704 | 0.7719 | +0.0000 (-0.0081 to +0.0084) | +0.0045 (-0.0161 to +0.0264) |
c. The 2025 interval includes 0, and the pooled point change is 0.0000. Holds.

**G4b passed** on all three conditions, so wants are adopted together with the thinned copies. Out-of-fold log loss:
G4 winner 0.6402, candidate 0.6257. The 100-round cap was hit (noted for M6). Per-family F1 on 2025, G4 winner ->
candidate: Data/AI 0.456 -> 0.499, DevOps 0.362 -> 0.409, Systems 0.464 -> 0.482, Web 0.845 -> 0.854, Mobile 0.589 ->
0.590, Game 0.233 -> 0.225. On 2024 and 2026 Game/Graphics falls (0.510 -> 0.469; 0.273 -> 0.218).
Slices, 2025 + 2024: Kenya n 52 0.7115; Africa n 420 0.7881.

short_profile_table, the winning model (test rows by how many model skills they ticked, wants as answered;
n / accuracy / top-3 / bucket baseline):
| Skills | 2025 | 2024 | 2026 asked |
|---|---|---|---|
| 0-2 (app needs 3) | 1,718 / 0.676 / 0.879 / 0.661 | 351 / 0.712 / 0.900 / 0.613 | 109 / 0.587 / 0.890 / 0.532 |
| 3 | 87 / 0.724 / 0.954 / 0.310 | 99 / 0.758 / 0.980 / 0.434 | 55 / 0.655 / 0.945 / 0.400 |
| 4-5 | 218 / 0.720 / 0.950 / 0.459 | 351 / 0.744 / 0.963 / 0.473 | 131 / 0.710 / 0.954 / 0.511 |
| 6-8 | 465 / 0.735 / 0.963 / 0.568 | 762 / 0.770 / 0.975 / 0.601 | 251 / 0.737 / 0.964 / 0.574 |
| 9-12 | 691 / 0.770 / 0.970 / 0.630 | 1,458 / 0.808 / 0.983 / 0.693 | 374 / 0.754 / 0.952 / 0.642 |
| 13+ | 2,853 / 0.804 / 0.978 / 0.769 | 5,731 / 0.817 / 0.981 / 0.770 | 1,165 / 0.784 / 0.969 / 0.756 |
Rows that ticked few skills are different people from those who ticked many (see each bucket's baseline); the
thinned sets above are the second view. The 3-skill buckets hold 87, 99 and 55 rows, so their figures are rough.

## 12 Nov 2026 - check: how to encode a skipped Interests step (evaluation only, no gate)
```
python experiments/skip_check.py --model models/candidates/hgb-plain-prior-2026-thin1-wants.joblib \
    --base models/candidates/hgb-plain-prior-2026.joblib --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv
```
Report: `reports/skip-check.json`. Test rows with full skills; the wants model is scored under three want patterns,
each compared with the no-wants base on the same rows (paired, 2,000 resamples).
| Set | Want pattern | Accuracy / macro F1 / top-3 | Minus base: accuracy | Minus base: macro F1 |
|---|---|---|---|---|
| 2025 (6,032) | base, no wants | 0.7455 / 0.5010 / 0.9423 | | |
| | real wants | 0.7541 / 0.5098 / 0.9465 | +0.0086 (+0.0025 to +0.0146) | +0.0088 (-0.0096 to +0.0259) |
| | all 0 | 0.7095 / 0.4569 / 0.9415 | -0.0360 (-0.0438 to -0.0280) | -0.0441 (-0.0627 to -0.0256) |
| | all missing | 0.7256 / 0.4582 / 0.9418 | -0.0199 (-0.0265 to -0.0133) | -0.0428 (-0.0619 to -0.0241) |
| 2024 (8,752) | base, no wants | 0.8019 / 0.6195 / 0.9761 | | |
| | real wants | 0.8038 / 0.6278 / 0.9767 | +0.0019 (-0.0037 to +0.0073) | +0.0083 (-0.0050 to +0.0214) |
| | all 0 | 0.8051 / 0.6115 / 0.9738 | +0.0032 (-0.0018 to +0.0078) | -0.0080 (-0.0206 to +0.0049) |
| | all missing | 0.7547 / 0.5365 / 0.9602 | -0.0472 (-0.0539 to -0.0404) | -0.0830 (-0.1016 to -0.0660) |
| 2026 asked (2,085) | base, no wants | 0.7516 / 0.5668 / 0.9549 | | |
| | real wants | 0.7544 / 0.5641 / 0.9597 | +0.0029 (-0.0086 to +0.0144) | -0.0027 (-0.0263 to +0.0218) |
| | all 0 | 0.7367 / 0.5338 / 0.9564 | -0.0149 (-0.0269 to -0.0029) | -0.0331 (-0.0592 to -0.0069) |
| | all missing | 0.7353 / 0.5284 / 0.9544 | -0.0163 (-0.0293 to -0.0034) | -0.0384 (-0.0653 to -0.0111) |
Both skip patterns are clearly worse than the no-wants base on 2025 and 2026 asked (accuracy and macro F1 intervals
wholly below 0). "All 0" is level on 2024; "all missing" is clearly worse on all three.

Test rows ticking fewer than 3 of the model's have options (per question: not asked / asked, none ticked / ticked):
| Set | 0 skills | 1 skill | 2 skills |
|---|---|---|---|
| 2025 (6,032) | 1,601: every have question "asked, none ticked" (libraries not asked) | 49 | 68 |
| 2024 (8,752) | 266: every question "asked, none ticked" | 26 | 59 |
| 2026 (3,391) | 1,326: about 1,313 not asked any question (chooser), about 13 asked and ticked none | 45 | 44 |
2025 and 2024 have no section chooser, so a respondent who left the whole technology section blank counts as "asked,
none ticked" in every question. These 1,601 2025 rows (26.5% of the 2025 test set) are almost all such blanks.
Per-question counts for 1 and 2 skills are in the report.

## 13 Nov 2026 - gate G5: the 15 roles as the target, summed into families (FAILED, not adopted)
Base: `hgb-plain-prior-2026-thin1-wants.joblib`. Candidate: the same recipe (plain, thinned copies with wants, tau out
of fold) trained on 15 roles (`features.ROLE_FAMILY`; AI/ML engineer joins data scientist, as 2023-24 asked them as
one role), with each family's probability the sum of its roles'. The prior adjustment is applied to the family sums.
```
python train.py ... --csv-2026 <path>/survey_2026.csv --weights none --adjust-prior --thin-copies 1 --wants \
    --target role --version 2026-11-13-hgb-plain-prior-2023-26-allq-thin1-wants-roles \
    --out models/candidates/hgb-plain-prior-2026-thin1-wants-roles.joblib
python evaluate.py --model models/candidates/hgb-plain-prior-2026-thin1-wants-roles.joblib --recipe bundle \
    --against models/candidates/hgb-plain-prior-2026-thin1-wants.joblib --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv --sets test thinned early_career slices skills roles --name gate-g5-roles
```
tau out of fold: 0.35 (OOF 0.7888 / 0.5990, against the base's 0.7944 / 0.6043); 86 boosting rounds.
Rule (G3b's, with the 2025 interval rule): adopt if, on both 2025 and 2024, accuracy rises by at least +0.5 points
or macro F1 by at least +0.01; and pooled early-career OOF accuracy is not lower; and the 2025 early-career paired
interval is not wholly below 0.

| Set | Base | Roles | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|
| 2025 | 0.7541 / 0.5098 / 0.9465 | 0.7492 / 0.5091 / 0.9478 | -0.0050 (-0.0106 to +0.0003) | -0.0007 (-0.0158 to +0.0147) | +0.0013 (-0.0025 to +0.0051) |
| 2024 | 0.8038 / 0.6278 / 0.9767 | 0.8002 / 0.6255 / 0.9752 | -0.0037 (-0.0085 to +0.0016) | -0.0023 (-0.0134 to +0.0097) | -0.0015 (-0.0038 to +0.0008) |
| 2026 | 0.7222 / 0.4571 / 0.9304 | 0.7128 / 0.4600 / 0.9272 | -0.0094 (-0.0171 to -0.0015) | +0.0029 (-0.0146 to +0.0206) | -0.0032 (-0.0080 to +0.0015) |
| 2026 asked | 0.7544 / 0.5641 / 0.9597 | 0.7391 / 0.5619 / 0.9549 | -0.0153 (-0.0278 to -0.0024) | -0.0023 (-0.0254 to +0.0206) | -0.0048 (-0.0115 to +0.0019) |
Early career, roles minus base (accuracy): 2026 n 243 -0.0206 (-0.0535 to +0.0123); 2025 n 531 -0.0038
(-0.0226 to +0.0132); 2024 n 1,073 -0.0196 (-0.0336 to -0.0065); 2023 n 1,857 -0.0086; pooled n 3,704 **-0.0119
(-0.0192 to -0.0046)**. OOF log loss: base 0.6257, roles 0.6602. Short sets, k<=8 mean change: macro F1 +0.0006,
accuracy -0.0035.
**G5 failed**: no gain on either set, and pooled early career falls. The candidate bundle was not kept.
F1 per family, base -> roles, 2025: Data/AI 0.499 -> 0.491, DevOps 0.409 -> 0.396, Game 0.225 -> 0.253, Mobile 0.590
-> 0.589, Systems 0.482 -> 0.474, Web 0.854 -> 0.851; 2024 Game 0.469 -> 0.493; 2026 Game 0.218 -> 0.243.

Per-family role gate for the app (Track X task X5), from the same run: within the true family, the role with the
highest probability against always naming that family's most common training role.
| Family | 2025: best role / most common (role) / gain | 2024 | 2026 (reported) | Gate |
|---|---|---|---|---|
| Data/AI | 0.6076 / 0.5316 (data-scientist) / +0.0759 | 0.7092 / 0.3471 / +0.3621 | 0.5436 / 0.4808 / +0.0627 | show roles |
| DevOps/Cloud | 0.5873 / 0.5063 (devops) / +0.0810 | 0.5030 / 0.3837 / +0.1193 | 0.4850 / 0.4378 / +0.0472 | show roles |
| Systems/Embedded | 0.7559 / 0.6025 (desktop) / +0.1534 | 0.7740 / 0.5643 / +0.2097 | 0.6352 / 0.5118 / +0.1234 | show roles |
| Web Developer | 0.6858 / 0.5917 (full-stack) / +0.0941 | 0.7349 / 0.5847 / +0.1503 | 0.6900 / 0.6188 / +0.0712 | show roles |
| Mobile Developer, Game/Graphics | one role each | | | keep the static list |
Role top-1 / top-3 / majority: 2025 0.5333 / 0.8345 / 0.4077; 2024 0.6098 / 0.8905 / 0.4214; 2026 0.4990 / 0.7883 /
0.4179. These role figures come from the role model that failed G5; using roles in the app would need that model
next to the family models.

## 12 Nov 2026 - HistGradientBoosting search on the thin1-wants recipe (no test rows; plan fixed before trial 1)
`experiments/hgb_search.py` (commit 7328cd6); results `reports/hgb-search.json`. Base recipe: plain, thinned copies,
wants, tau out of fold. Settings tried: learning rate {0.03, 0.05, 0.1, 0.2}, leaves {15, 31, 63, 127}, depth
{None, 6, 10}, L2 {0, 0.1, 1, 10}, min samples per leaf {20, 50, 100, 200}, max_iter 1000. Early stopping uses
20 rounds without gain on a stratified 10% split of each fit's own rows, made before any copies, and each part gets
its own copies (`train.fit_model` with `hgb`). The current recipe uses scikit-learn's own 10% split of the
already-augmented rows; it hit the 100-round cap.
```
python experiments/hgb_search.py --base models/candidates/hgb-plain-prior-2026-thin1-wants.joblib \
    --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv --trials 40      # stage 1
python experiments/hgb_search.py ... --confirm 3                                 # stage 2
```
Stage 1, 40 trials, each fitted on folds 2-5 and scored on fold 1 of the same StratifiedKFold(5, seed 42), log loss at
each trial's own tau. Best eight, then the references:
| Trial | Learning rate / leaves / depth / L2 / min leaf | Rounds | Fold-1 log loss | Accuracy | Macro F1 |
|---|---|---|---|---|---|
| t37 | 0.05 / 63 / none / 10 / 100 | 260 | 0.6045 | 0.7999 | 0.6188 |
| t06 | 0.1 / 31 / none / 10 / 200 | 205 | 0.6093 | 0.7974 | 0.6128 |
| t09 | 0.03 / 127 / 10 / 0.1 / 100 | 398 | 0.6113 | 0.7986 | 0.6145 |
| t10 | 0.03 / 127 / 10 / 0.1 / 20 | 364 | 0.6120 | 0.7988 | 0.6122 |
| t20 | 0.05 / 127 / 10 / 0.1 / 200 | 278 | 0.6134 | 0.7974 | 0.6151 |
| t04 | 0.1 / 127 / 10 / 10 / 100 | 206 | 0.6158 | 0.7961 | 0.6136 |
| t26 | 0.05 / 63 / 6 / 0.1 / 200 | 497 | 0.6172 | 0.7966 | 0.6157 |
| t31 | 0.2 / 15 / none / 10 / 20 | 180 | 0.6179 | 0.7954 | 0.6078 |
| current (the base recipe) | 0.1 / 31 / none / 0 / 20, 100-round cap | 100 | 0.6289 | 0.7937 | 0.6062 |
| cap (defaults, max_iter 1000) | 0.1 / 31 / none / 0 / 20 | 165 | 0.6424 | 0.7883 | 0.6018 |
Lifting the 100-round cap alone does not help ("cap" is worse than "current"); the gain comes with strong L2 and
larger leaves.

Stage 2, full out-of-fold over all 134,013 training rows, each at its own tau (the base: 0.6257 / 0.7944 / 0.6043):
| Trial | OOF log loss | Accuracy | Macro F1 | tau |
|---|---|---|---|---|
| **t37** | **0.6002** | 0.8010 | 0.6173 | 0.25 |
| t06 | 0.6152 | 0.7958 | 0.6147 | 0.30 |
| t09 | 0.6320 | 0.7925 | 0.6137 | 0.40 |
t37 is the tuned setting. The tuned wants model (`train.py ... --wants --hgb <t37>`) finished on 12 Nov: tau 0.25,
258 rounds, 193,500 nodes. Its PFM1 file is 5,248,114 bytes (5.0 MiB), against 1,008,022 bytes (0.96 MiB) for the
current wants model and 999,674 for the current no-wants model; the budget is 1 MB per model.

## 22 Dec 2026 - gate G6: the tuned HGB setting (t37) for the pair (FAILED)
Rule (plan, with the controller's size budget of 22 Dec): replace the current pair only if each side gains at least
+0.5 points of accuracy or +0.01 macro F1 on both the 2025 and 2024 test sets, AND exports to PFM1 with exact parity,
AND each phone file stays under 1 MB.
```
python evaluate.py --model models/candidates/hgb-tuned-2026-thin1-wants.joblib \
    --against models/candidates/hgb-plain-prior-2026-thin1-wants.joblib --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv --sets test thinned skills --name gate-g6-wants-side
```
Wants side, tuned minus current (paired, 2,000 resamples):
| Set | Current | Tuned | Paired acc | Paired macro F1 | Paired top-3 |
|---|---|---|---|---|---|
| 2025 | 0.7541 / 0.5098 / 0.9465 | 0.7563 / 0.5159 / 0.9503 | +0.0022 (-0.0028 to +0.0075) | +0.0061 (-0.0096 to +0.0234) | +0.0038 (+0.0005 to +0.0073) |
| 2024 | 0.8038 / 0.6278 / 0.9767 | 0.8112 / 0.6433 / 0.9771 | +0.0074 (+0.0026 to +0.0120) | +0.0155 (+0.0027 to +0.0278) | +0.0005 (-0.0015 to +0.0024) |
| 2026 | 0.7222 / 0.4571 / 0.9304 | 0.7316 / 0.4755 / 0.9298 | +0.0094 (+0.0029 to +0.0159) | +0.0184 (+0.0017 to +0.0350) | -0.0006 (-0.0056 to +0.0044) |
| 2026 asked | 0.7544 / 0.5641 / 0.9597 | 0.7683 / 0.5935 / 0.9612 | +0.0139 (+0.0033 to +0.0240) | +0.0294 (+0.0078 to +0.0519) | +0.0014 (-0.0043 to +0.0072) |
Parity: the tuned model written to PFM1 and read back gives the same probabilities as scikit-learn on all 20,260
test rows (largest difference 4.4e-16, same top family on every row). Size: 5,248,114 bytes (5.0 MiB), 258 rounds,
193,500 nodes, five times the 1 MB budget (current wants model: 1,008,022 bytes).
**G6 failed** on two counts: the 2025 gain is below both bars (+0.0022 accuracy, +0.0061 macro F1), and the file is
over the size budget. 2024 and 2026 gain beyond the noise. The no-wants side was not trained with t37: the pair
cannot pass once one side fails. The tuned wants bundle (11.3 MB joblib) is kept out of git at
`ml/models/candidates/hgb-tuned-2026-thin1-wants.joblib`.

## 22 Dec 2026 - gate: one skip-aware model in place of the pair (FAILED, the pair stays)
Rule (set by the controller on 12 Nov, before training): the single model replaces the pair only if, against each side
on that side's own inputs, no accuracy or macro F1 interval on 2025 or 2024 lies wholly below 0, and the 2025
early-career accuracy interval (out of fold) does not either. "Answered": the single model with real wants against the
wants model (`hgb-plain-prior-2026-thin1-wants`). "Skipped": the single model with every want cell missing against the
no-wants model (`hgb-plain-prior-2026-thin1`). Settings: the default recipe, since no tuned setting won G6; a random
half of each training copy's rows have their wants set to missing (`--skip-wants 0.5`, fixed before training).
```
python train.py ... --csv-2026 <path>/survey_2026.csv --weights none --adjust-prior --thin-copies 1 --wants \
    --skip-wants 0.5 --version 2026-12-22-hgb-plain-prior-2023-26-allq-thin1-wants-skip \
    --out models/candidates/hgb-plain-prior-2026-thin1-wants-skip.joblib
python evaluate.py --model models/candidates/hgb-plain-prior-2026-thin1-wants.joblib --recipe bundle \
    --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv --sets early_career --save-oof <dir> --name oof-current-wants
python evaluate.py --model models/candidates/hgb-plain-prior-2026-thin1.joblib --recipe bundle ... --name oof-current-nowants
python experiments/skip_gate.py --skip models/candidates/hgb-plain-prior-2026-thin1-wants-skip.joblib \
    --wants-side models/candidates/hgb-plain-prior-2026-thin1-wants.joblib \
    --nowants-side models/candidates/hgb-plain-prior-2026-thin1.joblib \
    --oof-wants <dir>/oof-current-wants.npz --oof-nowants <dir>/oof-current-nowants.npz --data-dir <survey folder> \
    --csv-2026 <path>/survey_2026.csv
```
tau out of fold: 0.35 (OOF 0.7916 / 0.6074); 100 rounds. Report: `reports/gate-skip-aware.json`. The first gate run
stopped at the early-career step: `evaluate.py --save-oof` stored the class labels as an object array, which needs
pickle to load. Labels are now stored as strings; the two saved files were converted once and the gate re-run with
the same command (its test-set lines were identical in both runs).

| Set | Answered: single minus wants model, acc | macro F1 | Skipped: single minus no-wants model, acc | macro F1 |
|---|---|---|---|---|
| 2025 | **-0.0073 (-0.0121 to -0.0025)** | -0.0039 (-0.0161 to +0.0089) | -0.0043 (-0.0090 to +0.0000) | -0.0087 (-0.0233 to +0.0047) |
| 2024 | -0.0037 (-0.0080 to +0.0008) | +0.0008 (-0.0102 to +0.0112) | **-0.0103 (-0.0145 to -0.0059)** | **-0.0180 (-0.0296 to -0.0072)** |
| 2026 | -0.0071 (-0.0133 to -0.0009) | -0.0043 (-0.0144 to +0.0061) | -0.0071 (-0.0133 to -0.0009) | +0.0037 (-0.0102 to +0.0173) |
| 2026 asked | -0.0110 (-0.0206 to -0.0014) | -0.0106 (-0.0249 to +0.0035) | -0.0091 (-0.0187 to +0.0000) | +0.0007 (-0.0184 to +0.0181) |
Early career, out of fold (accuracy): 2025 n 531 answered -0.0075 (-0.0245 to +0.0094), skipped +0.0019
(-0.0132 to +0.0188); 2024 n 1,073 answered -0.0177 (-0.0308 to -0.0047), skipped -0.0075; 2026 n 243 -0.0082 both;
2023 n 1,857 +0.0054 and -0.0027; pooled n 3,704 -0.0040 and -0.0038.
**Failed**: three intervals lie wholly below 0 (2025 answered accuracy; 2024 skipped accuracy and macro F1). The pair
stays. The bundle is kept out of git at `ml/models/candidates/hgb-plain-prior-2026-thin1-wants-skip.joblib`.

## 22 Dec 2026 - M6 part B environment
Installed with Nehemiah's approval (12 Nov, relayed by the controller), in a separate environment `ml/.venv-m6`
(git-ignored by `ml/.venv-*/`), from Python 3.12.10. Base packages are pinned to `ml/.venv`: numpy 2.5.4, pandas 3.0.6,
scikit-learn 1.9.1, joblib 1.6.0, scipy 1.18.1, threadpoolctl 3.7.0. Libraries, current stable from PyPI:
**LightGBM 4.7.0, CatBoost 1.2.10, XGBoost 3.5.0**. Nothing was installed into `ml/.venv`, nor added to
requirements.txt. Search script: `experiments/library_search.py` (plan in its docstring, fixed before any trial).

## 22 Dec 2026 - M7: temperature, check by shown score and the 90% set for the pair (gate run once)
Rule fixed before the gate: one temperature per model, fitted by out-of-fold log loss and applied after the prior
adjustment, z = (raw - tau * log_prior) / T, so every row keeps its order of families and the G4/G4b accuracy, macro
F1 and top-3 stand as gated. set_threshold by split conformal (the (n + 1) correction) on the out-of-fold rows, with
MatchEngine.closeSet's rule (families in descending score until they reach the threshold; the one that reaches it is
kept). Population: the app uses the wants model only when the student picked at least one want option, so that model is
fitted and checked on rows that ticked at least one want answer; the no-wants model on every row. Out-of-fold
predictions: the M6 part A files (`evaluate.py --recipe bundle --save-oof`, the bundles' own recipes). Target: in every
band of the shown score (whole percent, half up) with at least 200 rows, |mean shown - share right| <= 5 points.
Coverage check: 88% to 92% on each test set and inside each years band.
```
python calibrate.py fit --model models/candidates/hgb-plain-prior-2026-thin1.joblib --oof <dir>/oof-current-nowants.npz \
    --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv --version 2026-12-22-hgb-plain-tau-2023-26-allq-thin1 \
    --out models/candidates/2026-12-22-hgb-plain-tau-2023-26-allq-thin1.joblib --report experiments/reports/m7-fit-nowants.json
python calibrate.py fit --model models/candidates/hgb-plain-prior-2026-thin1-wants.joblib --oof <dir>/oof-current-wants.npz \
    ... --population wants_answered --version 2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants \
    --out models/candidates/2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants.joblib --report experiments/reports/m7-fit-wants.json
python calibrate.py gate --model models/candidates/2026-12-22-hgb-plain-tau-2023-26-allq-thin1.joblib \
    --oof <dir>/oof-current-nowants.npz ... --name gate-m7-nowants --calibration-out ../app/src/play/assets/calibration.json
python calibrate.py gate --model models/candidates/2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants.joblib \
    --oof <dir>/oof-current-wants.npz ... --population wants_answered --name gate-m7-wants \
    --calibration-out ../app/src/play/assets/calibration_wants.json
```
Fit, out of fold:
| Model | Rows | T | Log loss before / after | Worst band gap before / after | set_threshold | OOF coverage / mean set size |
|---|---|---|---|---|---|---|
| No wants | 134,013 | 0.8489 | 0.6402 / 0.6302 | +0.089 (40-60) / +0.032 | 0.772025 | 0.9000 / 1.538 |
| Wants (want picked) | 113,802 | 0.8995 | 0.5638 / 0.5597 | +0.044 (60-80) / +0.010 | 0.740898 | 0.9000 / 1.338 |
T below 1 sharpens: after the prior adjustment the scores understated (every band's share right was above its shown
score). For the record, the other placement (z = raw / T - tau * log_prior) gives T 0.831 and 0.866, out-of-fold
accuracy +0.0028 on both, and log loss 0.6220 and 0.5538. It reorders close calls, so the gated numbers would no longer
describe the model; not used.

Gate (test rows, once). Accuracy / macro F1 / top-3 equal the G4 and G4b runs (no-wants 2025 0.7415 / 0.4914 / 0.9425).
Bands: the largest gap among bands of at least 200 rows, before -> after the temperature; coverage of the 90% set and
its mean size.
| Set | No wants: n | worst gap before -> after | target | coverage / size | Wants: n | worst gap before -> after | target | coverage / size |
|---|---|---|---|---|---|---|---|---|
| 2025 | 6,032 | +0.109 -> +0.040 | met | 0.888 / 1.88 | 3,923 | +0.065 -> +0.025 | met | 0.892 / 1.44 |
| 2024 | 8,752 | +0.057 -> +0.011 | met | 0.904 / 1.44 | 8,148 | +0.050 -> -0.011 | met | 0.905 / 1.33 |
| 2026 (all usable) | 3,391 | +0.136 -> +0.066 | **not met** (40-60 and 60-80) | 0.885 / 2.12 | 1,756 | +0.080 -> +0.047 | met | 0.883 / 1.53 |
| 2026 asked | 2,085 | +0.076 -> +0.026 | met | 0.887 / 1.61 | 1,754 | +0.080 -> +0.047 | met | 0.883 / 1.53 |
| 2025 asked (>= 1 skill) | 4,431 | +0.073 -> -0.032 | met | 0.896 / 1.50 | 3,923 | as 2025 | met | 0.892 / 1.44 |
| 2024 asked (>= 1 skill) | 8,486 | +0.052 -> -0.003 | met | 0.906 / 1.39 | 8,148 | as 2024 | met | 0.905 / 1.33 |
The 0-40 band has fewer than 200 rows in every set, so it is not checked (its gaps are up to +0.056).
Coverage inside years bands (outside 0.88-0.92 only): no wants, 0-2 years: 2025 0.838 (n 117), 2024 0.924 (277), 2026
0.841 (69), 2026 asked 0.867 (30), 2025 asked 0.788 (66), 2024 asked 0.925 (265). Wants, 0-2 years: 2025 0.862 (58),
2026 0.767 (30), 2026 asked 0.750 (28); 2026 11+ 0.872 (1,186). Every other band is inside.
Early career, out of fold (n / accuracy / top-3): no wants 2026 243 / 0.576 / 0.856; 2025 531 / 0.670 / 0.891; 2024
1,073 / 0.772 / 0.918; 2023 1,857 / 0.827 / 0.955. Wants (want picked) 2026 90 / 0.644 / 0.900; 2025 269 / 0.736 / 0.933;
2024 946 / 0.803 / 0.939; 2023 1,720 / 0.827 / 0.962.
**Verdict:** the calibration target is met on every headline set for both models; it fails for the no-wants model on
the 2026 all-usable rows, which include 1,306 respondents asked no technology question (2026_asked meets it). The 90% set
holds the true family for 88.3% to 90.6% of rows on every set; inside the years bands it misses mainly for 0 to 2 years
(all such bands have fewer than 300 rows, and coverage is low on 2025 and 2026, high on 2024).
