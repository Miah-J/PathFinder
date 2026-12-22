# ML pipeline – dataset decision, experiments, training spec, API

## 1. Task
Supervised **multi-class classification**: skill profile → career family. The classifier's `predict_proba` gives a
probability per family; sorted, these are the ranked list and "match %" in the app. (Not regression – no number to
predict; not clustering – labels exist.)

## 2. Dataset chosen
**Stack Overflow Annual Developer Survey 2025** – `survey_results_public.csv`, **49,191 rows × 172 columns**, real
respondents. Target **DevType** (single-select in 2025). 148 Kenyan respondents, 1,178 across 44 African countries
(Country column – used only to slice evaluation results, never as a feature).

**Source (decided 13 Oct 2026): the official file**, from Stack Overflow's archive repo
(`StackExchange/Survey`, `packages/archive/2025/results.csv`; SHA-256 `2d1f6530…a2baa`, full hash in `ml/README.md`).
ResponseId runs 1–49,191 with no gaps, so it is the complete release. The Kaggle re-upload used for the Deliverable 1
exploration (`edoardogalli/…`) is 49,123 × 170 – 68 responses and 2 columns short. Report D1 figures as "Kaggle copy",
and all model results from D2 on as "official file"; say so once in the report rather than mixing them.

**Earlier surveys (decided 13 Oct 2026):** the 2024 and 2023 surveys from the same archive, same licence (ODbL). Their
role question is also single-select (no answer in 2023, 2024 or 2025 contains a `;`), so the same family mapping
applies (§5). The shipped model trains on all three years; the 2025 and 2024 surveys each hold out 20% as a test set,
and the 2023 survey only trains (§4d). Full SHA-256 and download commands are in `ml/README.md`.

| Survey file | Rows × columns | Usable rows (one of the six families) | SHA-256 |
|---|---|---|---|
| 2025 `survey_results_public.csv` | 49,191 × 172 | 30,159 | `2d1f6530…a2baa` |
| 2024 `survey_2024.csv` | 65,437 × 114 | 43,760 | `7f2c2dbf…cbe49` |
| 2023 `survey_2023.csv` | 89,184 × 84 | 61,315 | `828874a3…410c` |

The 2021 and 2022 surveys were also downloaded and tested as a stretch variant (§4d); they are not used. The 2026
survey was published on 6 Oct 2026; its raw data reached the archive by 10 Nov. The shipped model and the semester's
numbers stay on 2023 to 2025. Since 11 Nov 2026 candidate models (under `ml/models/candidates/`, not served) may also
train on 2026, with 20% of its usable rows held out as a third test set (§3b).

Columns used:
| Column | Meaning | Use |
|---|---|---|
| DevType | Respondent's role | **target**, grouped into families |
| LanguageHaveWorkedWith | languages used (semicolon multi-select) | feature, multi-hot |
| DatabaseHaveWorkedWith | databases used | feature, multi-hot |
| PlatformHaveWorkedWith | cloud/hosting platforms; 2025 also lists tools here (Docker, Kubernetes, Unity). 2023–24 asked tools in `ToolsTechHaveWorkedWith`, which is folded into this column | feature, multi-hot |
| WebframeHaveWorkedWith | web frameworks | feature, multi-hot |
| MiscTechHaveWorkedWith | libraries and frameworks (pandas, NumPy, Flutter, …); asked in 2023–24 only | feature, multi-hot; missing for 2025 rows |
| EdLevel | highest education (2021–24 "Something else" becomes the 2025 wording "Other (please specify):") | feature, one-hot |
| YearsCode | years coding incl. learning (numeric) | feature (strongest predictor); a blank takes the median of the training rows (12) |
| Age | age band | **not used** (decided: app doesn't ask; demographic) |
| Country | country | evaluation slice only (Kenya) |
| MainBranch | professional / learner / hobbyist | not used (§4f) |
Use the *HaveWorkedWith* columns, not *WantToWorkWith*. A blank skill cell in a year that asked the question = "ticked
none of these" (0). A question a year did not ask is **missing** (NaN), not 0: HistGradientBoosting handles NaN natively.
"Asked" is read per year from the options respondents actually ticked. Option names are matched case-insensitively and
spelled as in the newest year that asked them (`Node.JS` in 2024 and `Node.js` in 2025 are one column). Drop rows with
blank DevType (target can't be inferred).

## 3. Rejected datasets (keep this table – it's strong Deliverable 1/3 material)
Signal test = Random Forest accuracy vs majority baseline and random guess (1/classes).
| Dataset | Shape | Result | Verdict |
|---|---|---|---|
| CS Career Path Prediction (ministerjohn, Kaggle) | 8,000 × 28, 40 classes | 2.1% vs 2.5% random | labels random – reject |
| roo_data.csv (OmBaval/Career-Prediction-Model, GitHub) | 20,000 × 39, 34 classes | 3.4% vs 5.6% majority; grouped 7 cls 19.9% vs 22.6% | labels random – reject (a paper's 80% likely from oversampling before split) |
| CareerMapping.csv (TuhinPatra633, GitHub) | 9,179 × 28 | 100% ± 0.000 CV; 0 of 7,753 skill combos map to >1 role; 651 duplicates | deterministic rule – reject |
| Skill & Career Recommendation (Project 404, Kaggle) | 3,600 × 21, 72 classes | 99.9%; 50 cloned rows per career; mostly non-computing | reject |
| CS Students Career Prediction (devildyno, Kaggle) | 180 rows | 96.8% vs 8.3% | real-looking signal but tiny; fictional university, rule-like |
| AI-based Career Recommendation (adilshamim8, Kaggle) | 200 rows | 48.1% vs 6.7% | too small; free-text skills |
| devildyno + adilshamim merged | 232 rows, 4 shared features, 15 classes | 75.4% ± 3.4% (5-fold) | too thin; may learn source dataset |
| Career Recommendation (breejeshdhar, Kaggle) | 1,195 rows | 47.8%; 1,024 missing | messy |
| Faruque & Khushbu student dataset (sakir101/Career-prediction-main, Mendeley) | 212 real CS students, 1 feature (skills list) | 78.8% ± 3.8% vs 33% | real but one feature; "Development" vs "Software Development and Engineering" overlap |
| IT Job Roles Skills (Kaggle) | 493 job descriptions | no person side | not trainable – content source only |
| JetBrains Dev Ecosystem 2025 | 24,534 × 4,740 | single-role subset 90% one class; 94% vs 89.7% baseline | unusable labels; useful student subset as supporting evidence |

### 3b. Other publisher datasets considered (survey of sources, 13 Oct 2026)
The test for training data is strict: person-level rows that combine a **role label** with Stack Overflow's
**technology vocabulary**. Only Stack Overflow's own earlier surveys pass it.
| Dataset | Use | Why |
|---|---|---|
| **Stack Overflow 2023 + 2024** (official archive, ODbL) | **Training – adopted** (§4d–4e) | Same single-choice role question and skill questions; adds the game-engine and library questions |
| Stack Overflow 2021 + 2022 (official archive, ODbL) | Tested in §4d (variant D), **not adopted** | Same column names, but the role question is multi-select, so only respondents whose roles all map to one family are kept (this favours specialists). Result: no gain on the 2024 test rows (macro F1 −0.007) and 0.6 pt lower 2025 accuracy |
| **Stack Overflow 2026** (results published 6 Oct 2026) | **External test set – run 11 Nov 2026 (§4e)** | A newer year never seen in training is the strongest check that the model generalises. The archive index still listed the 2026 `data` as null on 13 Oct 2026; the raw data was there on 10 Nov and was scored on 11 Nov. The shipped model never trains on it; since 11 Nov candidate models may, with 20% of the 2026 usable rows held out (stratified on family, seed 42) and the 2025 and 2024 test rows unchanged |
| **O\*NET 31.0 Technology Skills** (US Dept of Labor, CC BY 4.0) | Complement – optional (done: `ml/onet_demand.py`) | Per occupation, which technologies are "Hot" or "In demand", from US job postings. It can order "Skills to build next" by demand, a first step towards Godwin's job-market request (US signal, say so). Families map to SOC codes 15-1254, 15-2051, 15-1244, 17-2061 and 15-1255.01; Mobile sits inside 15-1252 |
| ESCO v1.2.1 + Kenya's KeSCO 2022 (labourmarket.go.ke) | Complement – report only | ISCO-08 codes link our families to Kenya's official occupation list; cite it in the report |
| GitHub Innovation Graph – Kenya (CC0) | Complement – report only | What Kenyan developers use (languages and topics): context for the local-relevance discussion, not demand |
| asaniczka 1.3M LinkedIn Jobs & Skills 2024 (ODC-By) | Not now | Skills extracted automatically (noisy), mostly US/UK/CA/AU, and scraped from LinkedIn (a terms-of-service grey area) |
| Kaggle ML & DS Survey 2022 | Reject | Mostly data roles and no web-framework question: it would shift labels towards Data/AI |
| Python Developers Survey 2024 | Reject | Everyone uses Python, which distorts its signal; licence not stated |
| JetBrains Developer Ecosystem 2021–24 | Reject | The role question is multi-select and generic (same problem found in 2025); 2024 is CC BY-NC-SA |
| HackerRank 2018, State of JS 2025, DORA, Octoverse, GitLab, SlashData, GDC/IGDA | Reject | The role is seniority, not specialisation; or a single-technology population; or no respondent-level data published |
| Kenyan job postings (Techmap feed, World Bank 60k-ad study, KLMIS, BrighterMonday/Fuzu/MyJobMag) | Future work | No free licensable dataset: Techmap costs $2,400 a year, the World Bank published its report but not the data, KLMIS is aggregates only, and scraping the job boards carries ToS and ethics risk |

## 4. Results
### 4a. 2025-only reference run – `ml/train.py` as it was on 13 Oct 2026 (official 2025 file, seed 42, no Age)
The shipped model is now the multi-year model in §4e. This 2025-only run stays as the first model comparison (LR / RF / HGB
and the weighting schemes; `train.py --compare` repeats it on the shipped data, §4g) and as variant A of the gate in §4d
(`train.py --questions 2025` without `--extra-csv` trains the same HGB model on the same rows).
30,159 usable rows → 24,127 train / 6,032 test (stratified 80/20). 152 features. Raw output: `ml/train_report.txt` at
commit `b01b197` (the current file is the shipped model's run, §4e).

| Model | Accuracy | Macro F1 | Top-3 | Top-5 |
|---|---|---|---|---|
| Majority baseline (Web Developer) | 68.9% | – | – | – |
| Random guess (1/6) | 16.7% | – | – | – |
| Logistic Regression | 74.4% | 0.443 | 93.9% | 99.4% |
| Random Forest (300 trees) | 74.3% | 0.370 | 93.8% | 99.4% |
| HGB, no weights | 75.2% | 0.450 | 94.2% | 99.4% |
| HGB, inverse-frequency weights | 51.1% | 0.382 | 85.3% | 98.2% |
| **HGB, sqrt-dampened weights (chosen)** | **73.0%** | **0.496** | **93.7%** | **99.3%** |

Sqrt weights trade 2.2 pts of accuracy against unweighted HGB for the best macro F1 (+0.046) at the same top-3 –
i.e. the small families get found more often. Inverse weights over-correct and collapse accuracy.

Per family (chosen model, test set):
| Family | Precision | Recall | F1 | Test rows |
|---|---|---|---|---|
| Web Developer | 0.808 | 0.871 | 0.839 | 4,156 |
| Mobile Developer | 0.683 | 0.504 | 0.580 | 278 |
| Systems/Embedded | 0.484 | 0.466 | 0.475 | 639 |
| Data/AI | 0.504 | 0.420 | 0.458 | 474 |
| DevOps/Cloud | 0.467 | 0.319 | 0.379 | 395 |
| Game/Graphics | 0.288 | 0.211 | 0.244 | 90 |
Most errors are other families predicted as Web Developer (the confusion matrix is in `train_report.txt`).
→ Phase 2 should deliberately include students whose top match is Game/Graphics, DevOps/Cloud or Data/AI.

By years coding (baseline = share of the majority family in that band):
| Band | n | Accuracy | Band baseline | Top-3 |
|---|---|---|---|---|
| 0–2 yrs | 117 | 56.4% | 53.8% | 87.2% |
| 3–5 yrs | 658 | 75.1% | 71.3% | 93.8% |
| 6–10 yrs | 1,523 | 75.2% | 69.8% | 93.1% |
| 11+ yrs | 3,734 | 72.3% | 68.6% | 94.1% |
The 0–2 band – where most students sit – is barely above its own baseline (+2.6 pts) and drops to 87% top-3, on only
117 test rows. This is the headline limitation; report it, don't hide it.

Kenya test respondents: n = 20, accuracy 90%, top-3 90%, baseline 75%. Far too few to support any claim – mention
only as "too small to evaluate", which is exactly why Phase 2 exists.

### 4b. Is it real? Robustness checks on the 2025-only model (`ml/check_model.py` as it was on 13 Oct 2026; the shipped model's checks are in §4e)
- **Saved model re-scored** on its unseen test rows: same 73.0% / 0.496 / 93.7%. No feature is derived from DevType,
  Country or Age (no leakage).
- **Fair baselines on the same rows:** always "Web Developer" → 68.9% acc, macro F1 0.136. Always listing the three
  biggest families (Web, Systems, Data/AI) → 87.4% top-3. So the model's top-3 misses are 6.3% vs 12.6% – halved.
- **Shuffled-label control** (same pipeline, answers scrambled): 68.8% acc, macro F1 0.136, top-3 86.8% – exactly the
  baselines. The real model's gain comes from genuine skill → role signal.
- **Uncertainty:** 95% bootstrap intervals – accuracy 71.8–74.1%, macro F1 0.473–0.515, top-3 93.0–94.3%.
  5-fold CV: 73.4% ± 0.4, macro F1 0.498 ± 0.011, top-3 94.1% ± 0.3 – the split was not a lucky one.
- **Reading the match %** (top family's score vs how often it was right): 90–100% → right 95%; 80–90% → 91%;
  60–80% → 74%; 40–60% → 62%; under 40% → 51%. High scores can be taken roughly at face value; low scores
  understate (sqrt weights pull probability toward small families). Still present them as resemblance, not odds.

### 4c. Exploratory runs (early informal runs, Kaggle copy, included Age – history only, do not report as results)
| Setup | Rows | Accuracy | Baseline | Macro F1 | Top-3 |
|---|---|---|---|---|---|
| 21 raw roles, RF | 36,453 | 41.4% | 33.9% | – | – |
| 8 groups, RF | 34,222 | 65.2% | 60.7% | 0.293 | 83.3% (top-5 95.1%) |
| 8 groups, RF, balanced weights | | 54.2% | | 0.256 | |
| junior subset (≤ ~5 yrs) | 3,986 | 49.3% | 67.3% | | |
| no YearsCode/Age, skills+education only | | 51.9% | 60.7% | | |
| **6 families**, RF | | 73.9% | 68.9% | 0.382 | 93.7% |
| 6 families, Logistic Regression | | 74.8% | | 0.459 | 94.1% |
| 6 families, **HistGradientBoosting** | | 75.8% | | 0.470 | 94.3% |
| + extra skill columns (tools, misc, OS, embedded) | | 76.8% | | 0.506 | 95.2% |
| 18 specific roles, HGB | | 47.6% | 36.3% | 0.259 | 77.1% (top-5 86.5%) |
| Imbalance: inverse-frequency weights | | 55.1% | | 0.418 | 91.5% |
| **Imbalance: sqrt-dampened weights (chosen)** | | **74.4%** | 68.9% | **0.522** | **94.7%** |
| Imbalance: undersample majority | | 74.0% | | 0.512 | 95.0% |
Tuning (4 HGB configs) changed results <0.4 pt – data is the ceiling (~77%).
The reference run (4a) without Age lands within ~1.5 pts of these, as expected.

Why 6 families: Architect/Lead is seniority not a skill profile (F1 0.09); QA/Testing had ~68 test rows (F1 0.02).
Why not 18 roles: top-3 drops from ~95% to 77%. Specific role names are shown on the detail screen from static content.

Sqrt weights code:
```python
counts = pd.Series(y_train).value_counts()
w = pd.Series(y_train).map(lambda v: np.sqrt(len(y_train) / (len(counts) * counts[v]))).values
model.fit(X_train, y_train, sample_weight=w)
```

### 4d. Multi-year and all-questions comparison (A1, 13 Oct 2026)
Script: `ml/experiments/all_questions.py` (raw output `ml/experiments/all_questions_report.txt`). HGB with sqrt weights,
seed 42, as in 4a. Training years are stacked; a question a year did not ask is missing (NaN), not "not ticked" (0).
The 2025 and 2024 surveys are each split 80/20, stratified on family (seed 42), and scored on their own test rows.
2023 has no test set, so all its rows train the model. The 2025 test rows are the same 6,032 rows `train.py` holds out
(checked by `ResponseId`). Usable rows: 2025 30,159; 2024 43,760; 2023 61,315. The all-questions matrix has 266
features (152 are options 2025 asked). Variants B, C1 and C0.5 train on 120,450 rows; "older" means 2023 and 2024
(2021 and 2022 for variant D). A fills a blank YearsCode with the 2025 median (14), exactly as `train.py` does, and
reproduces the 4a row; the multi-year variants fill with the pooled median of their training years (12 for B, C1 and
C0.5; 11 for D, which adds 2021 and 2022).

| Variant | Train rows | 2025 test: Acc | Macro F1 | Top-3 | 2024 test: Acc | Macro F1 | Top-3 |
|---|---|---|---|---|---|---|---|
| A: 2025 only, 2025 questions | 24,127 | 73.0% | 0.496 | 93.7% | 77.0% | 0.556 | 96.4% |
| B: 2023–25, 2025 questions, older ×0.5 | 120,450 | 72.8% | 0.505 | 94.2% | 76.8% | 0.574 | 96.8% |
| **C1: 2023–25, all questions, older ×1.0 (winner)** | 120,450 | 72.6% | 0.499 | 93.7% | **78.3%** | **0.615** | 97.4% |
| C0.5: 2023–25, all questions, older ×0.5 | 120,450 | 72.7% | 0.496 | 93.8% | 78.2% | 0.612 | **97.6%** |
| D: C1 plus 2021–22 single-family rows (not adopted) | 173,836 | 72.0% | 0.503 | 94.3% | 77.6% | 0.609 | 97.3% |
| Majority baseline (Web Developer) | | 68.9% (n = 6,032) | | | 72.1% (n = 8,752) | | |

Per-family F1 on the 2024 test rows, and accuracy in the 0–2 years coding band (the weakest band):

| Variant | Web | Data/AI | DevOps/Cloud | Systems/Embedded | Mobile | Game/Graphics | 0–2 yrs, 2024 test (n = 277) | 0–2 yrs, 2025 test (n = 117) |
|---|---|---|---|---|---|---|---|---|
| A | 0.87 | 0.55 | 0.44 | 0.51 | 0.64 | 0.32 | 75.1% | 56.4% |
| B | 0.87 | 0.56 | 0.44 | 0.53 | 0.66 | 0.38 | 77.6% | 57.3% |
| C1 | 0.87 | 0.63 | 0.45 | 0.54 | 0.68 | 0.52 | 80.9% | 59.0% |
| C0.5 | 0.87 | 0.63 | 0.45 | 0.54 | 0.68 | 0.50 | 80.9% | 57.3% |
| D | 0.87 | 0.63 | 0.45 | 0.54 | 0.68 | 0.48 | 81.2% | 61.5% |

**Gate** (against A, 2024 macro F1 at least +0.02 and 2025 accuracy at most 0.5 pt lower; if none passes,
B ships. The plan does not say what to do when both pass; A1 takes the higher 2024 macro F1):
- C1: 2024 macro F1 +0.059, 2025 accuracy −0.40 pt → **passes**.
- C0.5: 2024 macro F1 +0.056, 2025 accuracy −0.25 pt → **passes**.
- **Winner: C1, trained on 2023–2025 with every question and older years weighted 1.0** (2024 macro F1 0.615 against 0.612).

Reading it: the gain is on the 2024 rows, the only test rows that carry the game-engine and library answers (macro F1
+0.06, Game/Graphics F1 0.32 → 0.52, Data/AI 0.55 → 0.63). On 2025 rows, which lack those answers, C1 is level with
A within the noise (95% bootstrap band ±1.2 pts accuracy, ±0.02 macro F1). Both weights pass, and C1 and C0.5 differ
by at most 0.2 pt of accuracy or top-3 and 0.003 macro F1, well inside that band: the choice of ×1.0 rests on the
tie-break (higher 2024 macro F1) and on being the simpler model, not on a real difference. Choosing between two
weights on the test rows is a small selection effect; A2 re-checks the final model on both test sets.
A reproduces the 4a row (73.0% / 0.496 / 93.7%, 0–2 years 56.4%) exactly. A first draft of the script filled a blank
YearsCode in A with the pooled median (12) instead of the 2025 median (14) and scored 73.2% / 0.496 / 93.6%; that moved
the gate (C1 then failed by 0.06 pt). Column order makes no difference: A gives identical results in train.py's order.

**Variant D (stretch): add the 2021 and 2022 surveys** (official archive; `survey_2021.csv` 81,101,949 bytes,
`survey_2022.csv` 108,829,270 bytes, SHA-256 in `ml/README.md`). Both years let respondents tick several roles, so a
respondent is kept only if every ticked role maps to the same family (`to_family_multiselect`). That leaves 28,359 of
83,439 rows in 2021 and 25,027 of 73,268 in 2022, and only 195 and 175 Game/Graphics rows, because game developers
usually tick other roles too. Education wording and a few option names are mapped to the 2023–25 wording (for example
"React.js" → "React", "AWS" → "Amazon Web Services (AWS)"); the old rows take the winner's weight (×1.0).
Rule: adopt D only if it adds at least 0.01 macro F1 on the 2024 test rows and keeps 2025 accuracy within 0.5 pt of
the winner.
- D vs C1: 2024 macro F1 −0.007, 2025 accuracy −0.63 pt → **not adopted**. The extra 53,386 rows change nothing on
  2024 except Game/Graphics (0.52 → 0.48) and cost 0.6 pt of 2025 accuracy. An earlier run with the 2021–22 rows at ×0.5
  scored 2024 macro F1 0.613, also no better than C1. The final model trains on 2023–2025 only.

### 4e. Shipped model – reference run (`ml/train.py` and `ml/check_model.py`, 13 Oct 2026, seed 42)
```
python train.py --csv survey_results_public.csv --extra-csv survey_2024.csv survey_2023.csv \
    --questions all --older-weight 1.0 --version 2026-10-13-hgb-sqrt-2023-25-allq
```
This is variant C1 of §4d: HGB with sqrt class weights, 2025 + 2024 + 2023, every technology question, older years ×1.0.
Usable rows 2025 30,159 · 2024 43,760 · 2023 61,315 (135,234). Train 120,450 (24,127 + 35,008 + 61,315), tested on 6,032
held-out 2025 rows and 8,752 held-out 2024 rows. 266 features (options ticked at least 50 times in the years that asked,
plus education and years coding), 78 boosting rounds. A blank YearsCode takes 12, the median of the training rows (the
median of all rows is also 12). The model that ships is the one that was scored, not refitted. Files: the artefact
`ml/models/pathfinder_model.joblib` (1.8 MB, committed, version string inside), raw output `ml/train_report.txt` and
`ml/check_report.txt`, machine-readable `ml/metrics.json` (gitignored).
The run reproduces the C1 row of §4d to the digit, and `train.py --questions 2025` without `--extra-csv` reproduces the
2025-only row of §4a (73.0% / 0.496 / 93.7%, 0–2 years 56.4%), so the rewritten script agrees with the one that made §4a.

| Test set | Rows | Accuracy | Macro F1 | Top-3 | Top-5 | Majority baseline (Web Developer) |
|---|---|---|---|---|---|---|
| 2025 respondents | 6,032 | **72.6%** | **0.499** | **93.7%** | 99.3% | 68.9% |
| 2024 respondents | 8,752 | **78.3%** | **0.615** | **97.4%** | 99.8% | 72.1% |
Each baseline is the share of "Web Developer" among that set's rows (the majority family of that year's training rows).
The two sets answer different questions. 2025 rows have no game-engine or library answers, so they are the like-for-like
test against §4a (level within the noise). 2024 rows have those answers, so they show what an app that asks every
question can reach.

Per family (precision / recall / F1, test rows):
| Family | 2025 test | Rows | 2024 test | Rows |
|---|---|---|---|---|
| Web Developer | 0.810 / 0.863 / 0.836 | 4,156 | 0.889 / 0.857 / 0.872 | 6,308 |
| Mobile Developer | 0.635 / 0.525 / 0.575 | 278 | 0.629 / 0.738 / 0.679 | 404 |
| Systems/Embedded | 0.523 / 0.427 / 0.470 | 639 | 0.525 / 0.556 / 0.540 | 863 |
| Data/AI | 0.469 / 0.447 / 0.458 | 474 | 0.588 / 0.689 / 0.634 | 533 |
| DevOps/Cloud | 0.444 / 0.342 / 0.386 | 395 | 0.458 / 0.435 / 0.446 | 503 |
| Game/Graphics | 0.266 / 0.278 / 0.272 | 90 | 0.462 / 0.596 / 0.520 | 141 |
Most errors are still other families predicted as Web Developer (confusion matrices in `train_report.txt`).

By years coding (band baseline = share of Web Developer in that band):
| Band | 2025 n | Accuracy | Band baseline | Top-3 | 2024 n | Accuracy | Band baseline | Top-3 |
|---|---|---|---|---|---|---|---|---|
| 0–2 yrs | 117 | 59.0% | 53.8% | 87.2% | 277 | 80.9% | 72.9% | 96.8% |
| 3–5 yrs | 658 | 72.6% | 71.3% | 93.6% | 1,232 | 80.0% | 74.4% | 96.7% |
| 6–10 yrs | 1,523 | 75.0% | 69.8% | 93.2% | 2,554 | 78.9% | 71.7% | 97.6% |
| 11+ yrs | 3,734 | 72.0% | 68.6% | 94.2% | 4,689 | 77.3% | 71.6% | 97.5% |
On the 2025 rows the 0–2 band is still the weakest and barely above its own baseline (+5.2 pts on only 117 rows, top-3
87.2%); that is the headline limitation. On the 2024 rows the same band is not the weakest (80.9%, +8.0 pts, n = 277).
The two sets disagree and this was not investigated; report both and lead with the 2025 band, the more conservative one.
Kenya test respondents: 2025 n = 20 (accuracy 85%, top-3 100%, baseline 75%); 2024 n = 32 (62.5%, top-3 90.6%,
baseline 65.6%). Far too few to say anything about Kenya, which is why Phase 2 exists.

**Checks on the shipped model** (`check_model.py`, raw output `ml/check_report.txt`):
- **Saved model re-scored** on both test sets: equal to the train report to 1e-9. The survey files were verified against
  the SHA-256 stored in the bundle. No feature is derived from DevType, Country or Age.
- **Fair baselines on the same rows:** always "Web Developer" gives 68.9% accuracy and macro F1 0.136 on 2025 rows,
  72.1% and 0.140 on 2024 rows. Always listing the three biggest families (Web, Systems, Data/AI) gives top-3 87.4% and
  88.0%, so the model's top-3 misses are 6.3% against 12.6% (2025) and 2.6% against 12.0% (2024).
- **Shuffled-label control** (same pipeline, answers scrambled): 2025 68.9% / macro F1 0.136 / top-3 87.5%; 2024 72.1% /
  0.140 / 87.8%. These are the baselines, so the model's gain comes from real skill-to-role signal.
- **Uncertainty**, 95% bootstrap intervals. 2025: accuracy 71.4–73.7%, macro F1 0.478–0.521, top-3 93.1–94.3%.
  2024: accuracy 77.4–79.2%, macro F1 0.598–0.631, top-3 97.1–97.7%. 5-fold cross-validation (fold k of the 2025 rows and
  of the 2024 rows held out, everything else trains): 2025 73.3% ± 0.4, macro F1 0.514 ± 0.005, top-3 94.1% ± 0.3;
  2024 78.8% ± 0.5, 0.625 ± 0.008, 97.5% ± 0.1. The test sets sit a little below the fold average, so the split was not a
  lucky one. The older-year weight was chosen on these test rows (§4d), a small selection effect inside the noise: the two
  weights differ by at most 0.2 pt.
- **Reading the match %** (top family's score vs how often it was right). 2025 rows: 90–100% right 95%; 80–90% 93%;
  60–80% 79%; 40–60% 60%; under 40% 59%. 2024 rows: 96%, 89%, 77%, 57%, 48%. High scores can be taken roughly at face
  value; low scores understate (sqrt weights pull probability toward small families). Still present them as resemblance,
  not odds.
- **Stack Overflow 2026 external test** (11 Nov 2026, the shipped model scored, nothing trained):
  ```
  python evaluate.py --model models/pathfinder_model.joblib --data-dir <survey folder> \
      --csv-2026 <path>/survey_2026.csv --sets test 2026 thinned slices --name shipped-2026
  ```
  File: `survey_2026.csv` from the archive (`packages/archive/2026/survey_results_public.csv`), 122,407,316 bytes,
  SHA-256 `ad520b4d…15fc2c`, 30,903 rows × 212 columns. 16,954 rows map to a family with the keyword rules unchanged.
  The other years' numbers do not move with the 2026 loader (re-scored to the digit). Report:
  `ml/experiments/reports/shipped-2026.json`.

  | 2026 rows | n | Accuracy (95% interval) | Macro F1 (95% interval) | Top-3 (95% interval) | Majority baseline (Web Developer) |
  |---|---|---|---|---|---|
  | Asked at least one technology question (headline) | 10,360 | 71.6% (70.7–72.4) | 0.535 (0.519–0.549) | 95.3% (94.9–95.7) | 67.9% |
  | All usable rows | 16,954 | 65.3% (64.6–66.0) | 0.429 (0.416–0.441) | 91.2% (90.7–91.6) | 67.5% |

  | Years coding | Headline n | Accuracy | Top-3 | Band baseline | All usable n | Accuracy | Top-3 | Band baseline |
  |---|---|---|---|---|---|---|---|---|
  | 0–2 | 139 | 58.3% | 91.4% | 61.9% | 312 | 40.1% | 84.9% | 59.0% |
  | 3–5 | 778 | 71.0% | 94.2% | 67.9% | 1,623 | 45.1% | 90.6% | 68.5% |
  | 6–10 | 2,142 | 71.8% | 94.9% | 68.2% | 3,909 | 65.6% | 89.3% | 68.2% |
  | 11+ | 7,301 | 71.8% | 95.6% | 67.9% | 11,110 | 68.9% | 92.1% | 67.4% |
  Early career (0–2 years, unseen rows, so scored directly): headline n 139, accuracy 58.3% (50.4–66.2), top-3 91.4%,
  baseline 61.9%; all usable n 312, 40.1% (34.6–45.5), top-3 84.9%, baseline 59.0%.
  Kenya: 30 headline rows (73.3%, baseline 80.0%), 47 usable rows. Too few to say anything about Kenya.

  Model options 2026 offered, per question (offered / model options): languages 47 / 55, databases 30 / 38, platforms
  48 / 83, web frameworks 31 / 39, libraries 0 / 41. The rest are missing for every 2026 row. The fate of every 2026
  option name, with its tick count, is in the report.

  What differs from earlier years, so the row is read correctly:
  - Respondents chose which technology sections to answer (`TechDropDown`). A question counts as asked of a respondent
    who answered it or whose chooser names its section; an unticked option is then 0. A skipped section is missing,
    not "none". 6,594 usable rows were asked none of the four questions; they are in "all usable rows" only.
  - No library question and no game engines: those columns are missing for every 2026 row, as libraries are for 2025.
    Options the model knows but 2026 did not offer are missing too (the per-year rule).
  - Renamed and mapped to the earlier names, for 2026 rows only: columns (`Role`, `Education`,
    `LanguagesHaveWorkedWith`, `DatabasesHaveWorkedWith`, `CloudPlatHaveWorkedWith`, `WebFrameworkHaveWorkedWith`),
    three education values (straight apostrophes, "Other, please specify") and five options ("Docker / Docker Compose",
    "Hetzner Cloud", "OVHcloud", "Maven", "SolidJS").
  - New role names stay out of the six families: "Software engineer" (219), "Solutions engineer, implementation
    engineer, or forward-deployed engineer" (244), "Platform engineer" (37), "Educator or instructor" (175).
  - The baseline is the most common family in each 2026 set (Web Developer); 2026 has no training rows.

### 4f. Levers tested before choosing the shipped model (13 Oct 2026, exploratory)
Scripts: `ml/experiments/prototypes/` (`accuracy_levers.py`, `multiyear.py`, `union_vocab.py`). Same model type as the
shipped one (HGB + sqrt weights), seed 42, stratified 80/20, the same test rows within each comparison. The 95% bootstrap
band is ±1.2 pts of accuracy and ±0.02 macro F1. The gated run in §4d re-ran levers 2 and 3 with the final code and is
the reportable one; its rows differ from these by up to 0.5 pt, inside the band.

**Lever 1 – the app must offer every option the model knows (largest, certain gain).** The app first showed 45
of the 142 skill options; Docker, Kubernetes and Terraform, which sit in the 2025 "platforms" question, were missing.
| 2025 test rows | Accuracy | Macro F1 | Top-3 | DevOps F1 |
|---|---|---|---|---|
| All options available (the figure in §4a) | 73.0% | 0.496 | 93.7% | 0.38 |
| What the app delivered (45 options) | 71.2% | 0.410 | 92.0% | 0.02 |
DevOps was almost never recommended. Fix: the app's skill lists are generated from the model (`ml/export_catalog.py`).

**Lever 2 – add the 2023 and 2024 surveys** (same single-choice role question; usable rows per family grow from 451 to
2,023 for Game/Graphics, 1,391 to 6,009 for Mobile and 1,974 to 8,082 for DevOps/Cloud).
| Training data, 2025 questions only (2025 test rows) | Accuracy | Macro F1 | Top-3 | 0–2 yrs top-3 |
|---|---|---|---|---|
| 2025 only | 73.0% | 0.496 | 93.7% | 87.2% |
| + 2024 + 2023 | 72.9% | 0.510 | 94.1% | 85.5% |
| + 2024 + 2023, older years weighted 0.5 | 73.3% | 0.513 | 94.1% | 89.7% |

**Lever 3 – ask what 2025 stopped asking: game engines and libraries** (Unity, Unreal, Godot; pandas, NumPy, TensorFlow,
PyTorch, Flutter, React Native, .NET). Trained on all three years with "not asked that year" as missing, scored on held-out
**2024** rows (the only rows with these answers; majority baseline 72.1%).
| Model, scored on held-out 2024 rows | Accuracy | Macro F1 | Top-3 | 0–2 yrs accuracy (n = 277) | Game F1 | Data/AI F1 |
|---|---|---|---|---|---|---|
| 2025 only, 2025 questions | 77.0% | 0.560 | 96.4% | 74.0% | 0.35 | 0.56 |
| 2023–25, 2025 questions | 77.1% | 0.578 | 96.7% | 77.6% | 0.38 | 0.58 |
| **2023–25, all questions** | **78.3%** | **0.615** | **97.4%** | **80.9%** | **0.52** | **0.63** |
On 2025 rows, which have no engine or library answers, the all-questions model is level (72.6% / 0.499 / 93.7%).

**Tested and rejected** (2025 data, all four questions):
| Lever | Accuracy | Macro F1 | Verdict |
|---|---|---|---|
| + operating systems question | 73.9% | 0.507 | Gain inside the noise band; students may tick their phone's OS |
| + IDEs / Stack Overflow tags / AI models / office tools | 73.1–73.7% | 0.489–0.505 | No clear gain |
| + "Which describes you?" (MainBranch) | 73.8% | 0.514 | Validity problem: 90.5% of rows are professionals, so a student choosing "I write code as part of my studies" would be read as a sysadmin or analyst |
| Tuned HGB (lr 0.05, 600 iterations) | 73.1% | 0.500 | Noise level |
| Juniors weighted ×3 | 72.9% | 0.491 | Worse overall; mixed for 0–2 years |
| Retrain on the app's 45 options only | 71.2% | 0.453 | Worse than giving the app all options |

### 4g. Model comparison on the shipped data (`train.py --compare`, 13 Oct 2026, seed 42)
```
python train.py --csv survey_results_public.csv --extra-csv survey_2024.csv survey_2023.csv \
    --questions all --older-weight 1.0 --version 2026-10-13-hgb-sqrt-2023-25-allq --compare
```
Same 120,450 training rows, 266 features and two test sets as §4e. Class weights: none = 1; inverse = n / (k × class
count); sqrt = its square root. Older years ×1.0. Logistic Regression runs unscaled (as in §4a) with not-asked imputed as 0
inside a Pipeline, and converged after 922 iterations (`max_iter` 2000). Random Forest (300 trees, `min_samples_leaf=2`)
and HGB take missing values as they are. The last row is the shipped model, scored again, so it equals §4e. Raw output:
`ml/train_report.txt`; machine-readable: `model_comparison` in `ml/metrics.json`.

| Model | 2025 test: Acc | Macro F1 | Top-3 | Top-5 | 2024 test: Acc | Macro F1 | Top-3 | Top-5 |
|---|---|---|---|---|---|---|---|---|
| Majority baseline (Web Developer) | 68.9% | – | – | – | 72.1% | – | – | – |
| Logistic Regression | 74.8% | 0.422 | 93.8% | 99.4% | 80.5% | 0.594 | 97.3% | 99.8% |
| Random Forest (300 trees) | 74.4% | 0.369 | 94.0% | 99.4% | 79.8% | 0.520 | 97.2% | 99.8% |
| HGB, no weights | 75.4% | 0.446 | 94.4% | 99.4% | 80.7% | 0.598 | 97.5% | 99.8% |
| HGB, inverse-frequency weights | 47.3% | 0.365 | 77.5% | 98.0% | 64.7% | 0.522 | 93.0% | 99.5% |
| **HGB, sqrt-dampened weights (shipped)** | **72.6%** | **0.499** | **93.7%** | 99.3% | **78.3%** | **0.615** | **97.4%** | 99.8% |

Reading it (the §4e bootstrap bands are about ±1.2 pts of accuracy and ±0.02 macro F1 on the 2025 rows):
- **Same pattern as §4a on the larger data.** The unweighted models (LR, RF, HGB) have the best accuracy, 74.4–75.4% on 2025
  rows and 79.8–80.7% on 2024 rows, and almost the same top-3 as the shipped model (within 0.7 pt). They get there by
  predicting Web Developer more often, so their macro F1 is lower: 0.369–0.446 on 2025 rows against 0.499 for sqrt weights.
- **Sqrt weights give the best macro F1 on both sets** (0.499 and 0.615) for 2.8 pts of accuracy on 2025 rows and 2.4 pts on
  2024 rows against unweighted HGB. The macro F1 gain over unweighted HGB is +0.053 on 2025 rows, beyond the band; on 2024 rows
  it is +0.017, inside it. So the choice rests on the small families being found more often (what a recommender is for),
  not on accuracy.
- **Inverse-frequency weights over-correct** (the imbalance point for Deliverable 3): accuracy falls to 47.3% on 2025 rows
  and 64.7% on 2024 rows, below the majority baselines of 68.9% and 72.1%, and top-3 to 77.5% and 93.0%, while macro F1 is
  lower than sqrt weights (0.365 and 0.522). Square-root dampening keeps most of the accuracy and still lifts the small
  families. The third imbalance option, undersampling the majority, was only tried in the exploratory runs (§4c: 74.0% /
  0.512 / 95.0% against 74.4% / 0.522 / 94.7% for sqrt weights) and is not repeated here.
- LR, RF and unweighted HGB differ from each other by about the width of the accuracy band on 2025 rows (74.4–75.4%), so do
  not rank them on accuracy; RF's macro F1 (0.369) is clearly the lowest.
- Because of the 0 imputation, LR cannot tell "not asked" from "not ticked"; HGB and RF can. Its scores here are what it
  reaches under that limit.

### 4h. Inputs tested for candidate models (11 to 12 Nov 2026, gated; the shipped model is unchanged)
Candidates only (`ml/models/candidates/`); each gate is one run, logged in `ml/experiments/LOG.md` with its paired
intervals. Base for both rows: HGB without class weights, prior adjusted afterwards (tau chosen out of fold),
trained on 2023 to 2026 with 20% of the 2026 rows held out. Cells are the paired change, candidate minus base.
| Input | Gate | 2025 test | 2024 test | Early career, pooled OOF accuracy | Verdict |
|---|---|---|---|---|---|
| Ticks per question and in all (`--counts`) | OOF log loss falls; no test metric drops over 0.2 points | acc -0.0020, macro F1 +0.0010 | acc +0.0009, macro F1 +0.0035 | -0.0019 | Rejected: OOF log loss rises (0.6367 to 0.6476) |
| "Want to work with" questions (`--wants`) | +0.5 points accuracy or +0.01 macro F1 on both sets; early career not lower | acc +0.0000, macro F1 +0.0096 | acc -0.0019, macro F1 +0.0116 | -0.0076 | Rejected: 2025 gain below both bars, and early career falls |
| Thinned training copies (`--thin-copies 1`, gate G4) | k<=8 short sets mean macro F1 +0.015; full-profile accuracy within -0.5 points | acc -0.0040, macro F1 -0.0096 | acc -0.0007, macro F1 -0.0004 | +0.0000 | **Adopted**: short sets macro F1 +0.0206, accuracy +0.0104 on average |
| Wants on top of thinned copies, wants thinned too (gate G4b, against G4) | k<=8 mean macro F1 +0.02 and accuracy not lower; full accuracy within -0.5 points; 2025 early-career interval not wholly below 0, pooled down by at most 0.01 | acc +0.0126 (+0.0070 to +0.0184), macro F1 +0.0183 | acc +0.0026, macro F1 +0.0087 | +0.0000 | **Adopted**: short sets macro F1 +0.0395, accuracy +0.0119 on average |
Wants alone failed (G3b). Trained with thinned copies, in which the want answers are thinned too, they pass G4b; the
adopted candidate was `hgb-plain-prior-2026-thin1-wants` (tau 0.30). It needs the app to ask what the student
wants to work with (the Interests step). Accuracy by number of skills ticked: `ml/experiments/LOG.md`, gate G4b.
Rejected earlier on the probes (10 Nov, `ml/experiments/all_out_probes_report.txt`): embedded tools (2024 only), how you
learned and coding activities gave no gain (2025 test 72.7 / 0.497 and 72.6 / 0.499 against 72.6 / 0.4995).

### 4i. Learner settings and the skip-aware model (12 Nov to 22 Dec 2026; candidates only)
Base: the current pair, `hgb-plain-prior-2026-thin1-wants` (Interests answered) and `hgb-plain-prior-2026-thin1`
(skipped). Search and gates in `ml/experiments/LOG.md`. Out-of-fold (OOF) figures are over the 134,013 training rows,
each at its own tau; test cells are paired changes against the current model.
| Candidate | OOF log loss | 2025 test, acc / macro F1 change | 2024 test | Phone file | Verdict |
|---|---|---|---|---|---|
| Current wants model (100-round cap) | 0.6257 | | | 0.96 MiB | kept |
| HGB tuned, t37: lr 0.05, 63 leaves, L2 10, min leaf 100, early stopping (gate G6) | 0.6002 | +0.0022 / +0.0061 | +0.0074 / +0.0155 | 5.0 MiB | Rejected: 2025 gain below the bars, and over the 1 MB budget |
| One model with half the copies' wants set to missing, in place of the pair | not measured (OOF accuracy 0.7916, macro F1 0.6074 at tau 0.35) | answered -0.0073 / -0.0039; skipped -0.0043 / -0.0087 | answered -0.0037 / +0.0008; skipped -0.0103 / -0.0180 | 0.96 MiB | Rejected: three intervals wholly below 0 |
The search scored 40 settings on one fold and confirmed the best three on all five; lifting the 100-round cap alone
made the model worse. Other libraries (LightGBM, CatBoost, XGBoost, logistic regression, a small network) follow in
part B under the same gate and size budget.

### 4j. The frozen on-device pair (22 Dec 2026; candidates for the Play build, the shipped model is unchanged)
`docs/MODEL_CARD.md` holds every metric of the pair by test set, family, years band, number of skills and slice, with
the known weak spots. The pair is the G4 and G4b models (§4h) with a temperature fitted out of fold (log in
`ml/experiments/LOG.md`, "M7"):
- no wants, `2026-12-22-hgb-plain-tau-2023-26-allq-thin1` (266 columns, used when no want option is picked);
- wants, `2026-12-22-hgb-plain-tau-2023-26-allq-thin1-wants` (522 columns, used when at least one is picked).
The bundles they were calibrated from are not kept in the repository; `ml/experiments/LOG.md` has the commands that
rebuild them. Both are exported to `app/src/play/assets/` (`model.pfm`, `model_wants.pfm`, each with its `calibration.json` version 2).

## 5. Family mapping (final, checked against the 2025, 2024 and 2023 DevType strings, 13 Oct 2026)
`to_family` in `ml/features.py` uses keyword rules, so the same rules serve all three years. Role names that exist in
only some years are marked. Usable rows are 2025 · 2024 · 2023; the 2025 column is what §4a used.
| Family label (must match careers.json) | DevType values | Rows |
|---|---|---|
| Web Developer | Developer, full-stack · Developer, back-end · Developer, front-end | 20,778 · 31,537 · 44,551 |
| Systems/Embedded | Developer, desktop or enterprise applications · Developer, embedded applications or devices · Hardware Engineer (2023–24 only) | 3,193 · 4,316 · 6,035 |
| Data/AI | Data engineer ("Engineer, data" in 2023) · Data scientist ("Data scientist or machine learning specialist" in 2023–24) · AI/ML engineer (2025 only) · Data or business analyst | 2,372 · 2,665 · 3,673 |
| DevOps/Cloud | DevOps engineer or professional ("DevOps specialist" in 2023–24) · System administrator · Cloud infrastructure engineer · Engineer, site reliability (2023–24 only) | 1,974 · 2,515 · 3,593 |
| Mobile Developer | Developer, mobile | 1,391 · 2,021 · 2,597 |
| Game/Graphics | Developer, game or graphics | 451 · 706 · 866 |
| (excluded) | Architect, software or solutions (2025 only) · Developer, QA or test · Cybersecurity or InfoSec professional ("Security professional" in 2023–24) · Database administrator or engineer · Developer, AI apps or physical AI (2025) and Developer, AI (2024) · Applied scientist (2025) · Student · Retired (2025) · managers, executives, founders · academic researcher · support · UX/design · financial analyst · 2023–24 only: Research & Development role, Scientist, Educator, Blockchain, Developer Experience, Developer Advocate, Designer, Marketing or sales professional · "Other" · blanks | |
The role question is single-select in 2023, 2024 and 2025 (no answer contains a `;`). 2021 and 2022 allowed several roles;
variant D of §4d kept only respondents whose roles all map to one family and was not adopted. "Engineer, site reliability"
and "Hardware Engineer" do not exist as 2025 options but are real 2023–24 roles that map as shown (covered by a test in
`ml/tests/test_features.py`).

**Why each exclusion:**
- Architect – seniority, not a skill profile (F1 0.09 in exploration). QA/test – too few rows to learn (F1 0.02).
- Cybersecurity – not one of the six families; adding a seventh needs a team decision (non-negotiable #1).
- **Rule for the three ambiguous 2025 roles:** a role joins a family only if (a) the job fits that family's description
  in `careers.json` **and** (b) a model trained on the unambiguous roles places most of its respondents in that family.
  Tested 13 Oct 2026 (HGB + sqrt weights, same split):

  | Role (rows) | Core model puts its respondents in | If mapped, own test rows recognised (top-1) | Effect on core test macro F1 (0.496) |
  |---|---|---|---|
  | Developer, AI apps or physical AI (236) | Web 67%, Data/AI 14%, Systems 12% | as Data/AI 19% · as Web 62% | as Data/AI 0.489 · as Web 0.495 |
  | Applied scientist (297) | Data/AI 39%, Systems 29%, Web 28% | as Data/AI 45% | 0.496 |
  | Database administrator or engineer (175) | Web 55%, Data/AI 17%, DevOps 10% | as Data/AI 9% · as DevOps 11% | 0.496 / 0.488 |

  None passes both tests. AI-apps developers *work* like web developers but their job title says AI, so either label
  misleads a student; applied scientists split three ways; DBAs fit no family. All three excluded – the same reasoning
  used for Architect and QA. Future work: if the 2026 survey separates "AI apps" from "physical AI", re-test.
- **"Developer, AI" (2024, 543 respondents)** is the predecessor of the excluded 2025 "AI apps or physical AI" role and is
  excluded by that reasoning; it was not tested separately on the 2024 rows. Without the exact-match rule in `to_family`
  its word-boundary `ai` rule would have sent it to Data/AI. The other 2023–24 roles outside the six families (Research &
  Development, Scientist, Educator, Blockchain, Developer Experience, Developer Advocate, Designer, Marketing or sales)
  match none of the keyword rules and drop out, as do the roles excluded in 2025.

## 6. Training spec (`ml/train.py`)
1. Read the 2025 survey (`--csv`) and each `--extra-csv` year (the year comes from the file name). Per year: fold
   ToolsTech into Platform (2023–24), apply the EdLevel renames, map DevType → family (keyword rules), drop unmapped, and
   record which options the year asked (`features.load_survey`). `train.py` prints every DevType answer it does not use.
2. Features (`features.build_all_questions_matrix`): multi-hot of the five technology questions (Language, Database,
   Platform, Webframe, MiscTech; column `<Question>_<Option>`): 1 ticked, 0 asked and not ticked, NaN not asked that year.
   One-hot EdLevel (`EdLevel_<value>`); YearsCode numeric (clip 0–50, a blank takes the median of the training rows).
   Drop options ticked fewer than 50 times (counted over every row, no labels, so it only decides which columns exist).
   `--questions 2025` keeps only the options 2025 asked and turns missing into 0 (the fallback variant B of §4d).
3. Split: the 2025 and 2024 rows each get a stratified 80/20 split on family, `random_state=42`. The 2023 rows (and any
   older year) all train.
4. Baselines per test set: majority class (the majority of that year's training rows) and random (1/k).
5. Model: HistGradientBoosting (seed 42) with sqrt class weights, times `--older-weight` for rows older than 2025.
   Metrics for each test set: accuracy, macro F1, top-3 / top-5, per-class report, confusion matrix, accuracy by YearsCode
   band (0–2, 3–5, 6–10, 11+), Kenya subset.
   Optional `--compare` (several minutes) also fits, on the same rows and test sets: LogisticRegression (`max_iter=2000`,
   a Pipeline imputes "not asked" as 0 because LR cannot take NaN), RandomForest (300 trees, `min_samples_leaf=2`, seed 42;
   it takes NaN natively in scikit-learn 1.9.1, which was checked), HGB without weights and HGB with inverse-frequency
   weights. It prints accuracy, macro F1, top-3 and top-5 for each model on both test sets, appends the table to the
   train report and adds it to `metrics.json` (`model_comparison`). The shipped HGB is scored, not refitted. Without
   `--compare` the output is unchanged. The result is §4g.
6. Save the bundle (`joblib`, `ml/models/pathfinder_model.joblib`):
   - `model`, `columns` (the 266 input columns, in order), `classes` (the six labels), `years_median`.
   - `lift` and `family_share` (family × option): the share of a family that ticked an option, and that share minus
     everyone's share. Both use only training rows whose year asked the question; a missing answer is unknown, not "no",
     so it is left out. `reasons` come from `lift`. A family with no asked row for an option has share NaN and lift 0.
   - `asked`: {year: {question: options that year offered}}, which says what the app may offer and how to encode a request.
   - `option_counts`: {question: {option: ticks among the training rows}}, for popularity order.
   - `meta`: `model_version`, `train_rows`, `rows`, `features`, `seed`, `questions`, `older_weight`, `min_positives`,
     the data file per year with its SHA-256, rows per year, and the metrics (accuracy, macro F1, top-3, top-5, baseline)
     of both test sets. `check_model.py` rebuilds the data from these and checks the hashes.
   `metrics.json` (gitignored) adds per-class scores, confusion matrices, band and Kenya baselines for each test set.
   The deployed model is the one evaluated (trained on the 80% splits), not refitted on all rows – so the app runs
   exactly the model whose numbers are reported.
For Deliverable 2, mirror these steps in a Colab notebook in `SemProject_MLEngine` (lecturer wants classification + weights).

## 7. API contract (`ml/serve.py` v2, consumed by the app)
`POST /recommend`
```json
{ "answers": { "LanguageHaveWorkedWith": ["Python","SQL"], "DatabaseHaveWorkedWith": ["PostgreSQL"],
               "PlatformHaveWorkedWith": ["Docker"], "WebframeHaveWorkedWith": ["Django"],
               "MiscTechHaveWorkedWith": ["Pandas"],
               "EdLevel": ["Some college/university study without earning a degree"] },
  "years_code": 1 }
```
Response:
```json
{ "model_version": "2026-10-13-hgb-sqrt-2023-25-allq",
  "recommendations": [ { "career": "Data/AI", "match_score": 64.2, "reasons": ["Python","SQL"] } ],
  "ignored": ["Bash/Shell"] }
```
`GET /health` returns `{ "ok": true, "model_version": "2026-10-13-hgb-sqrt-2023-25-allq", "classes": [ …six labels ], "train_rows": 120450 }`.
The API is live at https://pathfinder-xwsf.onrender.com/ (Render; first hosted on Azure App Service B1, South Africa North, at
https://pathfinder-api-ke.azurewebsites.net/, which stays up as a backup), started from
`ml/` with `gunicorn -w 2 -k uvicorn.workers.UvicornWorker --timeout 120 -b 0.0.0.0:8000 serve:app` (`ml/README.md`, "Azure
deploy"). The app calls it by default; a local server is `uvicorn serve:app` and `pathfinder.apiBaseUrl` in `local.properties`.
- All six families are returned, sorted by `match_score`. `reasons` = the user's options with the highest lift for that
  family (max 3).
- The app asks about every option, so a request is encoded with every option "asked": 1 if sent, 0 if not, never missing.
  An option that exists under two questions (for example `Supabase`, under Databases and Platforms) is sent under each.
- `ignored` lists option strings that match no model column (for example the old `Bash/Shell`, now
  `Bash/Shell (all shells)`). They are reported, never an error. A missing EdLevel is `EdLevel_Unknown`; years are
  clipped to 0–50.
- Requests with more than 300 options, strings over 200 characters or years outside 0–60 get 422. No request body is
  ever logged.
- Option strings are the survey's exact wording, using the newest year's spelling. EdLevel uses the curly ’; "Something
  else" is sent as `Other (please specify):`. The app reads its option lists from a catalog generated from the model
  (`ml/export_catalog.py`) instead of retyping them. The `careers.json` labels equal the model's classes (checked against the
  shipped bundle, 13 Oct 2026); recheck after any retrain.
Present scores as "how closely your skills resemble developers in each family", never as probability of success.

### Study sync (Phase 2): `POST /study/sync` (`ml/study_api.py`, `ml/study_db.py`)
For the 20–30 evaluation participants only: a student who entered a study code (P00–P99) in the app has their runs and
"does this match feel right?" answers synced in the background. Everyone else's data stays on the phone.
```
POST /study/sync        header  X-PathFinder-Key: <STUDY_API_KEY>
{ "participant_code": "P07",
  "runs": [ { "uuid": "3f2b8c1e-9d4a-4b6e-8f10-2a7c5d9e1b34", "created_at": 1760000000000,
              "model_version": "2026-10-13-hgb-sqrt-2023-25-allq", "education": "Bachelor’s degree (B.A., B.S., B.Eng., etc.)",
              "years": 2, "skills": ["Python", "SQL"],
              "results": [ { "career": "Data/AI", "score": 64 } ] } ],
  "feedback": [ { "uuid": "9c1d7a52-5b0e-4f3a-a6c8-0d2e4f6a8b10", "run_uuid": "3f2b8c1e-9d4a-4b6e-8f10-2a7c5d9e1b34",
                  "career": "Data/AI", "fits": false, "reason": "I would not enjoy this work",
                  "created_at": 1760000100000, "deleted": false } ] }
200 → { "accepted_runs": ["3f2b8c1e-…"], "accepted_feedback": ["9c1d7a52-…"] }
```
- **Key.** A missing or wrong `X-PathFinder-Key` is 401 (checked first, before the body is read, in constant time). If the server has no
  `STUDY_API_KEY` (unset or empty) every request is 503 `{"detail": "study sync not configured"}`: nothing is ever
  accepted without a key. The key and the database URL (`DATABASE_URL`) are App Service settings, never in the repo.
- **Whole request or nothing.** All rows are validated first and written in one transaction; any problem is a 422 and
  stores nothing. The 422 body lists only `loc`, `msg` and `type`, never the values sent. Bodies and keys are never logged.
- **Idempotent upserts.** `runs` and `feedback` are keyed by `uuid`: sending a row again replaces it, so a retry after a
  timeout is harmless. A change of answer is the old feedback row sent again with `"deleted": true` (a soft delete: the
  row and its answer stay for the record) plus the new answer as a new row with a new `uuid`. **Deletion is final:** once
  a feedback row is stored as deleted, a later copy with `"deleted": false` (for example a timed-out request that is
  processed late) leaves it deleted, so a changed answer is always a new `uuid`, never the old row switched back. The
  server stamps every stored row with `received_at` (UTC) on each upsert. The response lists the `uuid` of every run and
  feedback row in the request, each spelled as the app sent it; rows are never skipped.
- **`participant_code`** matches `^P[0-9]{2}$` (`P00` to `P99`, two ASCII digits; `P00` is the test code, `P01` to `P30` the
  planned participants; the database column is `VARCHAR(3)`) and applies to every row of the request. If a row is sent
  again under a different code, the last code wins. **`uuid` / `run_uuid`** are 32 hex digits, hyphenated 8-4-4-4-12 or not, in either
  case (send `UUID.randomUUID().toString()`); the server stores them lower case and hyphenated, so one row sent in two
  spellings is still one row. If a `uuid` appears twice in one request (in any spelling) the server merges the copies
  before writing: the last copy is stored, except that a feedback row marked `deleted` in any copy stays deleted.
- **Limits (422 beyond them).** At most 500 runs and 500 feedback items per request; at most 300 skills per run and 6
  entries in `results`; every string at most 200 characters, with no NUL character; `career` (in `feedback` and in each
  result) must be one of the six family labels exactly; `score` a number from 0 to 100; `years` a whole number 0–60;
  `created_at` a whole number of epoch milliseconds (0 to 2^63 − 1); `fits` and `deleted` real JSON booleans. `run_uuid`,
  `reason` and `deleted` may be left out (`null`, `null`, `false`). Fields the server does not know are ignored.
  `model_version` and `education` are required strings; **an empty string means unknown** (the app sends `""` for a run
  whose API response named no model version, or whose education option is no longer in its catalog) and is stored as is.
- **Storage.** Tables `study_runs` (`uuid` PK, `participant_code`, `created_at` BIGINT, `model_version`, `education`,
  `years`, `skills` JSON, `results` JSON, `received_at`) and `study_feedback` (`uuid` PK, `participant_code`, `run_uuid`
  nullable, `career`, `fits`, `reason` nullable, `created_at` BIGINT, `deleted`, `received_at`), created at startup. There
  are no foreign keys. PostgreSQL in production, SQLite (`ml/study.db`) when `DATABASE_URL` is not set.
