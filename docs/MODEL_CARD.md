# Model card: the PathFinder on-device pair (frozen 22 Dec 2026)

Facts and tables only. The shipped model
(`ml/models/pathfinder_model.joblib`, `2026-10-13-hgb-sqrt-2023-25-allq`, the live API) is not this card's subject
and does not change; ML_PIPELINE §4e describes it.

Sources: `ml/experiments/LOG.md` (gates G4, G4b, M7), `ml/experiments/reports/gate-m7-{nowants,wants}.json`,
`ml/experiments/reports/model-card-tables.json` (from `ml/experiments/model_card_tables.py`) and
`ml/experiments/reports/top3-baseline.json`. Every figure below is from those files.

## 1. The two models
| | No-wants model | Wants model |
|---|---|---|
| File | `ml/models/candidates/2026-12-22-hgb-plain-tau-2023-26-allq-thin1.joblib` | `ml/models/candidates/2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants.joblib` |
| Version | `2026-12-22-hgb-plain-tau-2023-26-allq-thin1` | `2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants` |
| Calibrated from | `2026-11-12-hgb-plain-prior-2023-26-allq-thin1` (gate G4) | `2026-11-12-hgb-plain-prior-2023-26-allq-thin1-wants` (gate G4b) |
| Used in the app when | the student picked no "want to work with" option | the student picked at least one |
| Input columns | 266 | 522 (the 266 plus 256 want columns) |
| Algorithm | HistGradientBoostingClassifier, seed 42, no class weights, 100 boosting rounds (the cap) | same |
| Prior adjustment | tau 0.30 | tau 0.30 |
| Temperature | 0.8489 | 0.8995 |
| 90% set threshold | 0.772025 | 0.740898 |
| Calibrated on | all out-of-fold training rows (134,013) | out-of-fold rows that ticked at least one want (113,802) |

Score for one profile: z = (raw score - tau x log prior) / temperature, then softmax over the six families. The
temperature keeps every row's order of families, so accuracy, macro F1 and top-3 equal the G4 and G4b gate runs.
tau was chosen out of fold: the highest macro F1 among taus whose accuracy is within 1.5 points of tau 0.

## 2. Data
| Survey (Stack Overflow, ODbL) | Usable rows | Training rows | Test rows | SHA-256 |
|---|---|---|---|---|
| 2025 `survey_results_public.csv` | 30,159 | 24,127 | 6,032 | `2d1f6530…a2baa` |
| 2024 `survey_2024.csv` | 43,760 | 35,008 | 8,752 | `7f2c2dbf…cbe49` |
| 2023 `survey_2023.csv` | 61,315 | 61,315 | none | `828874a3…410c` |
| 2026 `survey_2026.csv` | 16,954 | 13,563 | 3,391 | `ad520b4d…15fc2c` |
| Total | 152,188 | 134,013 | 18,175 | |
Test rows are stratified 20% splits on family (seed 42); the 2025 and 2024 test rows are the shipped model's test
rows. Each training row also has one thinned copy that keeps 3 to 15 of its ticked skills (gate G4); in the wants
model the copy's wants are thinned too (gate G4b). Copies are made inside each fit only.

Target: DevType grouped into six families with the keyword rules of ML_PIPELINE §5. The four 2026 role names outside
the families ("Software engineer", "Solutions engineer ...", "Platform engineer", "Educator or instructor") are left out.

Inputs: have-worked-with options of five questions (languages 55, databases 38, platforms and tools 83, web
frameworks 39, libraries 41), the same five as want-to-work-with in the wants model, education (9 columns) and years
coding (clipped 0 to 50). An option is a column if it was ticked at least 50 times. A question a year did not ask is
missing, not "no". 2025 and 2026 asked no library question; 2026 rows left a section missing when the respondent's
section chooser skipped it.

**Not used:** age, gender, country (country only slices the results), "which describes you" (MainBranch), operating
systems, IDEs, AI models, Stack Overflow tags, how the respondent learned, coding activities, tick counts per
question (rejected at gate G3a), want answers without thinned copies (rejected at G3b).

## 3. Test sets
| Set | Meaning |
|---|---|
| 2025, 2024, 2026 | every held-out usable row of that year |
| 2026_asked | 2026 test rows asked at least one of the four technology questions (the 2026 headline set) |
| 2025_asked, 2024_asked | test rows that ticked at least one model skill (2025 and 2024 had no section chooser, so a blank technology section reads as "asked, none ticked") |
| wants rows | for the wants model: rows of the set that ticked at least one want, the rows the app gives it |
Baseline: share of the most common family (Web Developer) in that set.

Top-3 has its own baseline, because naming the three biggest families (Web Developer, Systems/Embedded, Data/AI)
for everyone is already right most of the time. On the same rows, for the no-wants model:
| Set | n | Always the three biggest | Model top-3 | Misses, baseline -> model |
|---|---|---|---|---|
| 2025 | 6,032 | 0.8735 | 0.9425 | 12.6% -> 5.8% |
| 2024 | 8,752 | 0.8803 | 0.9763 | 12.0% -> 2.4% |
| 2026 | 3,391 | 0.8723 | 0.9316 | 12.8% -> 6.8% |
| 2026_asked | 2,085 | 0.8743 | 0.9592 | 12.6% -> 4.1% |
| 2025, 0-2 years coding | 117 | 0.7863 | 0.855 | 21.4% -> 14.5% |

The baseline is in `ml/experiments/reports/top3-baseline.json` (from `ml/experiments/top3_baseline.py`), with every
years band.

## 4. Headline metrics
No-wants model, every row of each set:
| Set | n | Accuracy | Macro F1 | Top-3 | Log loss | ECE | Baseline |
|---|---|---|---|---|---|---|---|
| 2025 | 6,032 | 0.7415 | 0.4914 | 0.9425 | 0.7824 | 0.0258 | 0.6890 |
| 2024 | 8,752 | 0.8012 | 0.6191 | 0.9763 | 0.5830 | 0.0115 | 0.7207 |
| 2026 | 3,391 | 0.7175 | 0.4589 | 0.9316 | 0.8754 | 0.0482 | 0.6753 |
| 2026_asked | 2,085 | 0.7458 | 0.5649 | 0.9592 | 0.7287 | 0.0159 | 0.6772 |
| 2025_asked | 4,431 | 0.7655 | 0.5647 | 0.9675 | 0.6649 | 0.0166 | 0.6908 |
| 2024_asked | 8,486 | 0.8040 | 0.6276 | 0.9795 | 0.5675 | 0.0106 | 0.7211 |

Wants model on the rows the app gives it (test rows that ticked at least one want). On 2025 and 2024 every such row
also ticked a skill, so the "asked" sets are the same rows:
| Set | n | Accuracy | Macro F1 | Top-3 | Log loss | ECE | Baseline |
|---|---|---|---|---|---|---|---|
| 2025 | 3,923 | 0.7859 | 0.5880 | 0.9737 | 0.6210 | 0.0202 | 0.6939 |
| 2024 | 8,148 | 0.8092 | 0.6384 | 0.9801 | 0.5467 | 0.0107 | 0.7231 |
| 2026 | 1,756 | 0.7597 | 0.5725 | 0.9624 | 0.7043 | 0.0243 | 0.6822 |
| 2026_asked | 1,754 | 0.7594 | 0.5716 | 0.9624 | 0.7040 | 0.0236 | 0.6830 |

Wants model on every row (wants as answered, including rows with none; the app never sends it such a row):
| Set | n | Accuracy | Macro F1 | Top-3 | Log loss | ECE | Baseline |
|---|---|---|---|---|---|---|---|
| 2025 | 6,032 | 0.7541 | 0.5098 | 0.9465 | 0.7626 | 0.0487 | 0.6890 |
| 2024 | 8,752 | 0.8038 | 0.6278 | 0.9767 | 0.5677 | 0.0096 | 0.7207 |
| 2026 | 3,391 | 0.7222 | 0.4571 | 0.9304 | 0.8753 | 0.0665 | 0.6753 |
| 2026_asked | 2,085 | 0.7544 | 0.5641 | 0.9597 | 0.7216 | 0.0298 | 0.6772 |
| 2025_asked | 4,431 | 0.7824 | 0.5869 | 0.9725 | 0.6329 | 0.0218 | 0.6908 |
| 2024_asked | 8,486 | 0.8067 | 0.6364 | 0.9796 | 0.5517 | 0.0097 | 0.7211 |

The wants rows are a different group from all rows (respondents who answered the want questions), so do not compare
the two models across these tables. The paired comparison on the same rows is gate G4b in `ml/experiments/LOG.md`
(2025 accuracy +0.0126, interval +0.0070 to +0.0184; 2024 +0.0026, interval -0.0029 to +0.0079).
A skipped want step encoded as all 0 or all missing loses 2 to 5 points of accuracy on 2025 against the no-wants
model (skip check, 12 Nov), which is why the app switches models instead.

## 5. Calibration and the 90% set (gate M7, test rows scored once)
Target: in every band of shown score with at least 200 rows, the mean shown score and the share right differ by at
most 5 points. Worst such gap before -> after the temperature; coverage of the 90% set and its mean size.
| Set | No wants: n | gap | target | coverage / size | Wants rows: n | gap | target | coverage / size |
|---|---|---|---|---|---|---|---|---|
| 2025 | 6,032 | +0.109 -> +0.040 | met | 0.888 / 1.88 | 3,923 | +0.065 -> +0.025 | met | 0.892 / 1.44 |
| 2024 | 8,752 | +0.057 -> +0.011 | met | 0.904 / 1.44 | 8,148 | +0.050 -> -0.011 | met | 0.905 / 1.33 |
| 2026 | 3,391 | +0.136 -> +0.066 | **not met** | 0.885 / 2.12 | 1,756 | +0.080 -> +0.047 | met | 0.883 / 1.53 |
| 2026_asked | 2,085 | +0.076 -> +0.026 | met | 0.887 / 1.61 | 1,754 | +0.080 -> +0.047 | met | 0.883 / 1.53 |
| 2025_asked | 4,431 | +0.073 -> -0.032 | met | 0.896 / 1.50 | as 2025 | | | |
| 2024_asked | 8,486 | +0.052 -> -0.003 | met | 0.906 / 1.39 | as 2024 | | | |

Bands shipped in `calibration.json` (2025 test rows, mean shown / share right / n):
| Band | No wants | Wants rows |
|---|---|---|
| 0-40 | 0.358 / 0.338 / 142 | 0.351 / 0.396 / 106 |
| 40-60 | 0.526 / 0.566 / 1,680 | 0.505 / 0.511 / 699 |
| 60-80 | 0.669 / 0.708 / 1,744 | 0.703 / 0.728 / 995 |
| 80-90 | 0.850 / 0.852 / 927 | 0.848 / 0.872 / 831 |
| 90-100 | 0.944 / 0.942 / 1,539 | 0.945 / 0.956 / 1,292 |

For reference only (not shipped): the same bands over the 2025 and 2024 test rows pooled.
| Band | No wants | Wants rows |
|---|---|---|
| 0-40 | 0.358 / 0.367 / 305 | 0.355 / 0.368 / 220 |
| 40-60 | 0.521 / 0.548 / 2,983 | 0.508 / 0.504 / 1,790 |
| 60-80 | 0.685 / 0.705 / 3,631 | 0.703 / 0.716 / 2,738 |
| 80-90 | 0.850 / 0.847 / 2,511 | 0.849 / 0.856 / 2,383 |
| 90-100 | 0.950 / 0.943 / 5,354 | 0.951 / 0.950 / 4,940 |

The 90% set among test rows with 0-2 years of coding (coverage / n), also in each `calibration.json` as
`early_career_set_coverage` (the 2025 figure leads). One threshold serves every band; the 0-2 band is not given its own.
| Set | No wants | Wants rows |
|---|---|---|
| 2025 | 0.838 / 117 | 0.862 / 58 |
| 2024 | 0.924 / 277 | 0.917 / 253 |
| 2026 | 0.841 / 69 | 0.767 / 30 |
| 2026_asked | 0.867 / 30 | 0.750 / 28 |

The 2026 miss: the set holds 1,306 test rows asked none of the four technology questions. The app never sends such a
profile, because it needs at least 3 skills. On 2026_asked, which leaves them out, the target is met.

## 6. Per family
F1 (test rows of the family), no-wants model:
| Set | Data/AI | DevOps/Cloud | Game/Graphics | Mobile | Systems/Embedded | Web |
|---|---|---|---|---|---|---|
| 2025 | 0.456 (474) | 0.362 (395) | 0.233 (90) | 0.589 (278) | 0.464 (639) | 0.845 (4,156) |
| 2024 | 0.629 (533) | 0.457 (503) | 0.510 (141) | 0.693 (404) | 0.541 (863) | 0.886 (6,308) |
| 2026 | 0.423 (287) | 0.353 (233) | 0.273 (63) | 0.449 (137) | 0.428 (381) | 0.828 (2,290) |
| 2026_asked | 0.571 (155) | 0.466 (148) | 0.345 (40) | 0.636 (74) | 0.525 (256) | 0.846 (1,412) |
| 2025_asked | 0.571 (318) | 0.433 (289) | 0.272 (69) | 0.718 (193) | 0.532 (501) | 0.862 (3,061) |
| 2024_asked | 0.637 (520) | 0.469 (481) | 0.515 (138) | 0.709 (386) | 0.548 (842) | 0.887 (6,119) |

Precision / recall, no-wants model:
| Set | Data/AI | DevOps/Cloud | Game/Graphics | Mobile | Systems/Embedded | Web |
|---|---|---|---|---|---|---|
| 2025 | 0.549 / 0.390 | 0.464 / 0.296 | 0.304 / 0.189 | 0.716 / 0.500 | 0.565 / 0.393 | 0.793 / 0.906 |
| 2024 | 0.612 / 0.647 | 0.533 / 0.400 | 0.549 / 0.475 | 0.701 / 0.686 | 0.571 / 0.513 | 0.871 / 0.900 |
| 2026 | 0.538 / 0.348 | 0.525 / 0.266 | 0.319 / 0.238 | 0.623 / 0.350 | 0.552 / 0.349 | 0.762 / 0.906 |
| 2026_asked | 0.562 / 0.581 | 0.525 / 0.419 | 0.319 / 0.375 | 0.623 / 0.649 | 0.557 / 0.496 | 0.834 / 0.859 |

F1 (test rows of the family), wants model on the wants rows:
| Set | Data/AI | DevOps/Cloud | Game/Graphics | Mobile | Systems/Embedded | Web |
|---|---|---|---|---|---|---|
| 2025 | 0.641 (284) | 0.480 (262) | 0.272 (59) | 0.699 (161) | 0.559 (435) | 0.877 (2,722) |
| 2024 | 0.670 (501) | 0.512 (451) | 0.465 (133) | 0.740 (368) | 0.554 (803) | 0.888 (5,892) |
| 2026 | 0.608 (134) | 0.513 (126) | 0.299 (34) | 0.626 (56) | 0.531 (208) | 0.859 (1,198) |
| 2026_asked | 0.602 (132) | 0.513 (126) | 0.299 (34) | 0.626 (56) | 0.531 (208) | 0.859 (1,198) |

Precision / recall, wants model on the wants rows:
| Set | Data/AI | DevOps/Cloud | Game/Graphics | Mobile | Systems/Embedded | Web |
|---|---|---|---|---|---|---|
| 2025 | 0.641 / 0.641 | 0.525 / 0.443 | 0.318 / 0.237 | 0.691 / 0.708 | 0.579 / 0.540 | 0.864 / 0.890 |
| 2024 | 0.643 / 0.701 | 0.575 / 0.461 | 0.451 / 0.481 | 0.716 / 0.766 | 0.563 / 0.545 | 0.886 / 0.891 |
| 2026 | 0.577 / 0.642 | 0.556 / 0.476 | 0.303 / 0.294 | 0.610 / 0.643 | 0.549 / 0.514 | 0.854 / 0.864 |

F1, wants model on every row (the same rows as the no-wants tables above, so these two compare directly):
| Set | Data/AI | DevOps/Cloud | Game/Graphics | Mobile | Systems/Embedded | Web |
|---|---|---|---|---|---|---|
| 2025 | 0.499 | 0.409 | 0.225 | 0.590 | 0.482 | 0.854 |
| 2024 | 0.659 | 0.497 | 0.469 | 0.714 | 0.543 | 0.885 |
| 2026 | 0.434 | 0.396 | 0.218 | 0.427 | 0.437 | 0.832 |
| 2026_asked | 0.587 | 0.518 | 0.282 | 0.608 | 0.535 | 0.855 |

## 7. By years of coding
n / accuracy / top-3 / band baseline, no-wants model:
| Set | 0-2 | 3-5 | 6-10 | 11+ |
|---|---|---|---|---|
| 2025 | 117 / 0.607 / 0.855 / 0.538 | 658 / 0.751 / 0.935 / 0.713 | 1,523 / 0.754 / 0.935 / 0.698 | 3,734 / 0.739 / 0.950 / 0.686 |
| 2024 | 277 / 0.819 / 0.978 / 0.729 | 1,232 / 0.804 / 0.969 / 0.744 | 2,554 / 0.807 / 0.976 / 0.717 | 4,689 / 0.796 / 0.978 / 0.716 |
| 2026 | 69 / 0.536 / 0.884 / 0.522 | 325 / 0.732 / 0.935 / 0.689 | 786 / 0.719 / 0.926 / 0.660 | 2,211 / 0.720 / 0.934 / 0.683 |
| 2026_asked | 30 / 0.567 / 0.967 / 0.533 | 163 / 0.773 / 0.982 / 0.687 | 455 / 0.765 / 0.965 / 0.659 | 1,437 / 0.740 / 0.955 / 0.685 |
| 2025_asked | 66 / 0.667 / 0.864 / 0.545 | 407 / 0.786 / 0.966 / 0.715 | 1,089 / 0.782 / 0.964 / 0.700 | 2,869 / 0.758 / 0.971 / 0.687 |
| 2024_asked | 265 / 0.826 / 0.981 / 0.732 | 1,173 / 0.807 / 0.974 / 0.743 | 2,464 / 0.810 / 0.980 / 0.716 | 4,584 / 0.799 / 0.981 / 0.717 |

n / accuracy / top-3 / band baseline, wants model on the wants rows (under 30 rows: n only):
| Set | 0-2 | 3-5 | 6-10 | 11+ |
|---|---|---|---|---|
| 2025 | 58 / 0.724 / 0.931 / 0.552 | 362 / 0.818 / 0.975 / 0.713 | 978 / 0.809 / 0.970 / 0.699 | 2,525 / 0.774 / 0.976 / 0.692 |
| 2024 | 253 / 0.834 / 0.984 / 0.743 | 1,117 / 0.825 / 0.970 / 0.741 | 2,391 / 0.815 / 0.982 / 0.720 | 4,387 / 0.801 / 0.982 / 0.719 |
| 2026 | 30 / 0.600 / 0.933 / 0.533 | 141 / 0.787 / 0.979 / 0.667 | 399 / 0.794 / 0.967 / 0.669 | 1,186 / 0.749 / 0.960 / 0.692 |
| 2026_asked | 28 | 141 / 0.787 / 0.979 / 0.667 | 399 / 0.794 / 0.967 / 0.669 | 1,186 / 0.749 / 0.960 / 0.692 |

Early career (0-2 years), out of fold over the training rows (n / accuracy / top-3, 95% interval for accuracy):
| Year | No wants | Wants (want-picked rows) |
|---|---|---|
| 2026 | 243 / 0.576 / 0.856 (0.514-0.642) | 90 / 0.644 / 0.900 (0.544-0.744) |
| 2025 | 531 / 0.670 / 0.891 (0.631-0.706) | 269 / 0.736 / 0.933 (0.684-0.788) |
| 2024 | 1,073 / 0.772 / 0.918 (0.746-0.797) | 946 / 0.803 / 0.939 (0.776-0.829) |
| 2023 | 1,857 / 0.827 / 0.955 (0.810-0.844) | 1,720 / 0.827 / 0.962 (0.809-0.844) |

## 8. By number of skills
Test rows grouped by how many model have-skills they ticked (2025; n / accuracy / top-3). Rows that ticked few
skills are different people from rows that ticked many.
| Skills | No wants | Wants rows |
|---|---|---|
| 3 | 87 / 0.701 / 0.943 | 69 / 0.754 / 0.957 |
| 4-5 | 218 / 0.711 / 0.945 | 176 / 0.739 / 0.949 |
| 6-8 | 465 / 0.712 / 0.953 | 397 / 0.743 / 0.970 |
| 9-12 | 691 / 0.753 / 0.965 | 623 / 0.769 / 0.968 |
| 13+ | 2,853 / 0.788 / 0.974 | 2,561 / 0.804 / 0.979 |
2024 and 2026_asked are in each model's `calibration.json` under `by_skills`.

The same people with fewer skills (thinned test sets: each row keeps at most k of its ticked skills, at random or
its most common; accuracy / macro F1 / top-3; the wants rows have their wants cut to at most k too):
| k | Mode | No wants 2025 | No wants 2024 | Wants 2025 | Wants 2024 |
|---|---|---|---|---|---|
| 3 | random | 0.698 / 0.349 / 0.916 | 0.728 / 0.417 / 0.945 | 0.704 / 0.383 / 0.919 | 0.739 / 0.443 / 0.952 |
| 3 | popular | 0.711 / 0.309 / 0.906 | 0.749 / 0.334 / 0.929 | 0.719 / 0.339 / 0.916 | 0.767 / 0.418 / 0.945 |
| 5 | random | 0.708 / 0.401 / 0.920 | 0.746 / 0.487 / 0.954 | 0.714 / 0.420 / 0.927 | 0.755 / 0.504 / 0.963 |
| 5 | popular | 0.720 / 0.367 / 0.915 | 0.765 / 0.425 / 0.940 | 0.731 / 0.406 / 0.926 | 0.782 / 0.507 / 0.954 |
| 8 | random | 0.718 / 0.443 / 0.932 | 0.759 / 0.525 / 0.960 | 0.729 / 0.458 / 0.937 | 0.773 / 0.554 / 0.967 |
| 8 | popular | 0.730 / 0.413 / 0.924 | 0.777 / 0.507 / 0.953 | 0.744 / 0.448 / 0.931 | 0.794 / 0.572 / 0.965 |
| 12 | random | 0.731 / 0.464 / 0.938 | 0.778 / 0.570 / 0.969 | 0.739 / 0.472 / 0.942 | 0.782 / 0.580 / 0.972 |
| 12 | popular | 0.738 / 0.450 / 0.933 | 0.796 / 0.574 / 0.963 | 0.753 / 0.482 / 0.942 | 0.802 / 0.595 / 0.972 |
These thinned sets use every test row, not only the wants rows.

## 9. Slices
Education, Kenya and Africa (n / accuracy / top-3 / baseline; under 30 rows: n only), no-wants model:
| Slice | 2025 | 2024 | 2026 | 2026_asked |
|---|---|---|---|---|
| Secondary school | 361 / 0.687 / 0.920 / 0.706 | 592 / 0.780 / 0.973 / 0.752 | 212 / 0.656 / 0.920 / 0.646 | 134 / 0.701 / 0.970 / 0.694 |
| Some college, no degree | 736 / 0.746 / 0.942 / 0.723 | 1,091 / 0.784 / 0.970 / 0.731 | 377 / 0.751 / 0.947 / 0.703 | 232 / 0.741 / 0.961 / 0.664 |
| Associate degree | 196 / 0.776 / 0.944 / 0.730 | 287 / 0.805 / 0.951 / 0.725 | 92 / 0.750 / 0.924 / 0.717 | 59 / 0.763 / 0.932 / 0.712 |
| Bachelor's degree | 2,703 / 0.769 / 0.945 / 0.727 | 3,943 / 0.815 / 0.980 / 0.751 | 1,559 / 0.760 / 0.933 / 0.716 | 945 / 0.783 / 0.966 / 0.712 |
| Master's degree | 1,693 / 0.732 / 0.948 / 0.630 | 2,337 / 0.801 / 0.981 / 0.671 | 926 / 0.676 / 0.928 / 0.622 | 579 / 0.722 / 0.955 / 0.637 |
| Professional degree | 208 / 0.577 / 0.933 / 0.519 | 311 / 0.740 / 0.961 / 0.585 | 148 / 0.554 / 0.932 / 0.574 | 99 / 0.616 / 0.919 / 0.586 |
| Primary school | 48 / 0.542 / 0.875 / 0.583 | 74 / 0.797 / 0.973 / 0.770 | 30 / 0.600 / 0.867 / 0.600 | 15 |
| Other | 73 / 0.658 / 0.932 / 0.630 | 117 / 0.761 / 0.940 / 0.752 | 39 / 0.615 / 0.923 / 0.564 | 19 |
| Kenya | 20 | 32 / 0.656 / 0.844 / 0.656 | 11 | 8 |
| Africa | 167 / 0.731 / 0.916 / 0.695 | 253 / 0.806 / 0.964 / 0.767 | 87 / 0.701 / 0.966 / 0.644 | 53 / 0.717 / 0.962 / 0.623 |

Wants model on the wants rows:
| Slice | 2025 | 2024 | 2026 |
|---|---|---|---|
| Secondary school | 239 / 0.757 / 0.958 / 0.732 | 556 / 0.777 / 0.975 / 0.752 | 120 / 0.733 / 0.950 / 0.692 |
| Some college, no degree | 484 / 0.798 / 0.965 / 0.733 | 1,012 / 0.791 / 0.972 / 0.732 | 200 / 0.770 / 0.965 / 0.700 |
| Associate degree | 133 / 0.812 / 0.970 / 0.714 | 271 / 0.790 / 0.967 / 0.731 | 54 / 0.796 / 0.926 / 0.741 |
| Bachelor's degree | 1,731 / 0.809 / 0.980 / 0.737 | 3,659 / 0.825 / 0.983 / 0.753 | 794 / 0.797 / 0.976 / 0.718 |
| Master's degree | 1,127 / 0.767 / 0.977 / 0.624 | 2,185 / 0.814 / 0.985 / 0.675 | 482 / 0.728 / 0.952 / 0.629 |
| Professional degree | 134 / 0.672 / 0.948 / 0.522 | 291 / 0.718 / 0.969 / 0.584 | 76 / 0.566 / 0.934 / 0.566 |
| Primary school | 26 | 68 / 0.853 / 0.956 / 0.794 | 15 |
| Other | 41 / 0.732 / 0.951 / 0.659 | 106 / 0.764 / 0.953 / 0.755 | 14 |
| Kenya | 16 | 27 | 7 |
| Africa | 118 / 0.780 / 0.966 / 0.712 | 242 / 0.814 / 0.979 / 0.764 | 49 / 0.755 / 0.959 / 0.633 |
Full education labels and the "asked" sets: `ml/experiments/reports/model-card-tables.json`.

## 10. Known weak spots
- **Early careers.** 0-2 years is the weakest band on 2025 and 2026 for both models (2025 test 0.607 no wants, on 117
  rows; out of fold 2026 0.576 and 2025 0.670). The 90% set covers fewer than 90% there: no wants 0.838 (2025, n 117),
  0.841 (2026, n 69), 0.788 (2025_asked, n 66); wants 0.862 (2025, n 58), 0.767 (2026, n 30). On 2024 the same band
  is above 90% (0.924).
- **Game/Graphics with wants.** On the same rows, the wants model's Game/Graphics F1 is lower than the no-wants
  model's on 2024 (0.469 against 0.510), 2026 (0.218 against 0.273) and 2026_asked (0.282 against 0.345), and level
  on 2025 (0.225 against 0.233), on 40 to 141 test rows. On its own wants rows it is 0.272 (2025), 0.465 (2024) and
  0.299 (2026). It is the lowest family F1 for both models on every set.
- **DevOps/Cloud** is found less than half the time on 2025 and 2026 (recall 0.27 to 0.30 for no wants on all rows).
- **Most errors are other families predicted as Web Developer** (Web recall about 0.90, every other family's recall
  below 0.70 on 2025).
- **2026 all usable rows, no wants: calibration target not met** (40-60 band +0.066, 60-80 band +0.065). The set
  includes about 1,300 rows asked no technology question; 2026_asked meets the target.
- **Short profiles.** With at most 3 skills, macro F1 drops to 0.31 to 0.44 on the thinned sets (full profiles 0.49
  to 0.64).
- **Kenya.** 20 to 32 test rows per year; too few to say anything.
- **Population.** The training rows are survey respondents, most of them working developers; students are a small
  share. Scores are resemblance to developers in each family, not odds of success.

## 11. Size and export
Both models are exported to the PFM1 format for the Play flavour (`app/src/play/assets/`, M9). The file holds the
trees, tau / temperature and the log prior; the export refuses a bundle whose adjustment PFM1 cannot express. File
sizes and Python parity are in M9's record.
