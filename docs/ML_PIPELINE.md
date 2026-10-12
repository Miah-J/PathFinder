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

Columns used:
| Column | Meaning | Use |
|---|---|---|
| DevType | Respondent's role | **target**, grouped into families |
| LanguageHaveWorkedWith | languages used (semicolon multi-select) | feature, multi-hot |
| DatabaseHaveWorkedWith | databases used | feature, multi-hot |
| PlatformHaveWorkedWith | cloud/hosting platforms | feature, multi-hot |
| WebframeHaveWorkedWith | web frameworks | feature, multi-hot |
| EdLevel | highest education | feature, one-hot |
| YearsCode | years coding incl. learning (numeric) | feature (strongest predictor) |
| Age | age band | **not used** (decided: app doesn't ask; demographic) |
| Country | country | evaluation slice only (Kenya) |
| MainBranch | professional / learner / hobbyist | optional filter |
Use the *HaveWorkedWith* columns, not *WantToWorkWith*. Blank skill cells = "used none of these" (fill with empty
string before `get_dummies`), not unknown. Drop rows with blank DevType (target can't be inferred).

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

## 4. Results
### 4a. Reference run – `ml/train.py` on the official file (13 Oct 2026, seed 42, no Age)
30,159 usable rows → 24,127 train / 6,032 test (stratified 80/20). 152 features. Raw output: `ml/train_report.txt`;
machine-readable: `ml/metrics.json` (gitignored – regenerate with `train.py`).

| Model | Accuracy | Macro F1 | Top-3 | Top-5 |
|---|---|---|---|---|
| Majority baseline (Web Developer) | 68.9% | – | – | – |
| Random guess (1/6) | 16.7% | – | – | – |
| Logistic Regression | 74.4% | 0.443 | 93.9% | 99.4% |
| Random Forest (300 trees) | 74.3% | 0.370 | 93.8% | 99.4% |
| HGB, no weights | 75.2% | 0.450 | 94.2% | 99.4% |
| HGB, inverse-frequency weights | 51.1% | 0.382 | 85.3% | 98.2% |
| **HGB, sqrt-dampened weights (chosen, deployed)** | **73.0%** | **0.496** | **93.7%** | **99.3%** |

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

### 4b. Is it real? Robustness checks (`ml/check_model.py`, 13 Oct 2026)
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

### 4c. Exploratory runs (Claude chats, Kaggle copy, included Age – history only, do not report as results)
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
reproduces the 4a row; the multi-year variants fill with the pooled median of their training years (12).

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

**Gate** (plan D1: against A, 2024 macro F1 at least +0.02 and 2025 accuracy at most 0.5 pt lower; if none passes,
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

## 5. Family mapping (final, checked against the 2025 DevType strings, 13 Oct 2026)
| Family label (must match careers.json) | 2025 DevType values | Rows |
|---|---|---|
| Web Developer | Developer, full-stack · Developer, back-end · Developer, front-end | 20,778 |
| Systems/Embedded | Developer, desktop or enterprise applications · Developer, embedded applications or devices | 3,193 |
| Data/AI | Data engineer · AI/ML engineer · Data scientist · Data or business analyst | 2,372 |
| DevOps/Cloud | DevOps engineer or professional · System administrator · Cloud infrastructure engineer | 1,974 |
| Mobile Developer | Developer, mobile | 1,391 |
| Game/Graphics | Developer, game or graphics | 451 |
| (excluded) | Architect, software or solutions · Developer, QA or test · Cybersecurity or InfoSec professional · Database administrator or engineer · Developer, AI apps or physical AI · Applied scientist · Student · Retired · managers, executives, founders · academic researcher · support · UX/design · financial analyst · "Other" · blanks | |
"Engineer, site reliability" and "Hardware Engineer" no longer exist as 2025 options.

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

## 6. Training spec (`ml/train.py`)
1. Load CSV. Map DevType → family (keyword rules), drop unmapped.
2. Features: multi-hot of the 4 skill columns (prefix `<Column>_<Option>`), one-hot EdLevel (`EdLevel_<value>`),
   YearsCode numeric (clip 0–50, median fill). Drop features with < 50 positives.
3. Stratified 80/20 split, `random_state=42`.
4. Baselines: majority class, random (1/k).
5. Models: LogisticRegression, RandomForest, HistGradientBoosting (+ sqrt weights). Metrics: accuracy, macro F1,
   top-3 / top-5, per-class report, confusion matrix, accuracy by YearsCode band (0–2, 3–5, 6–10, 11+), Kenya subset.
6. Save bundle (`joblib`): model, feature columns, classes, per-family skill lift (for "reasons"), metadata
   (rows, train rows, CSV SHA-256). `metrics.json` adds per-class scores, confusion matrix, band and Kenya baselines.
   The deployed model is the one evaluated (trained on the 80% split), not refitted on all rows – so the app runs
   exactly the model whose numbers are reported.
For Deliverable 2, mirror these steps in a Colab notebook in `SemProject_MLEngine` (lecturer wants classification + weights).

## 7. API contract (`ml/serve.py`, consumed by the app)
`POST /recommend`
```json
{ "answers": { "LanguageHaveWorkedWith": ["Python","SQL"], "DatabaseHaveWorkedWith": ["PostgreSQL"],
               "PlatformHaveWorkedWith": [], "WebframeHaveWorkedWith": ["Django"],
               "EdLevel": ["Some college/university study without earning a degree"] },
  "years_code": 1 }
```
Response:
```json
{ "recommendations": [ { "career": "Data/AI", "match_score": 64.2, "reasons": ["Python","SQL"] } ] }
```
All six families are returned, sorted. `reasons` = user's skills with the highest lift for that family (max 3).
Option strings must match the survey exactly (the app's `SkillCatalog.kt` uses survey wording; EdLevel uses curly ’).
A string with no model column is silently ignored, so check after any catalog change. 2025 wording that differs from
earlier years: `Bash/Shell (all shells)`; education "Something else" sends `Other (please specify):`. Verified
13 Oct 2026: every SkillCatalog option and education value maps to a model column, and the `careers.json` labels equal
the model's classes.
Present scores as "how closely your skills resemble developers in each family", never as probability of success.
