# ML pipeline – dataset decision, experiments, training spec, API

## 1. Task
Supervised **multi-class classification**: skill profile → career family. The classifier's `predict_proba` gives a
probability per family; sorted, these are the ranked list and "match %" in the app. (Not regression – no number to
predict; not clustering – labels exist.)

## 2. Dataset chosen
**Stack Overflow Annual Developer Survey 2025** – `survey_results_public.csv`, **49,123 rows × 170 columns**, real
respondents. Target **DevType** (single-select in 2025). 147 Kenyan respondents, 1,047 across Africa (Country column –
used only to slice evaluation results, never as a feature).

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
| Age | age band | **recommend NOT using** (app doesn't ask; demographic) |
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

## 4. Experiments so far (exploratory, in Claude chats – reproduce before reporting)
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
**Caveat:** those runs included `Age`; retrain without it (app doesn't collect it) and report the new numbers.

Why 6 families: Architect/Lead is seniority not a skill profile (F1 0.09); QA/Testing had ~68 test rows (F1 0.02).
Why not 18 roles: top-3 drops from ~95% to 77%. Specific role names are shown on the detail screen from static content.

Sqrt weights code:
```python
counts = pd.Series(y_train).value_counts()
w = pd.Series(y_train).map(lambda v: np.sqrt(len(y_train) / (len(counts) * counts[v]))).values
model.fit(X_train, y_train, sample_weight=w)
```

## 5. Family mapping (verify exact 2025 DevType strings with value_counts!)
| Family label (must match careers.json) | DevType values (2024/2025 wording – confirm) |
|---|---|
| Web Developer | Developer, full-stack · Developer, front-end · Developer, back-end |
| Mobile Developer | Developer, mobile |
| Data/AI | Data scientist / ML specialist · Engineer, data · AI/ML engineer · Data or business analyst |
| DevOps/Cloud | DevOps specialist · Cloud infrastructure engineer · Engineer, site reliability · System administrator |
| Systems/Embedded | Developer, embedded applications or devices · Developer, desktop or enterprise applications · Hardware Engineer |
| Game/Graphics | Developer, game or graphics |
| (excluded) | Architect/lead roles, QA/test, Student, Retired, managers, executives, educators, researchers, designers, marketing, "Other", blanks |
Note: an earlier chat message listed "Security" among the 8 groups but the measured runs never showed it; security
professionals are excluded in `ml/train.py`. Decide explicitly and document. `train.py` prints every unmapped DevType
value and its count – review that list.

## 6. Training spec (`ml/train.py`)
1. Load CSV. Map DevType → family (keyword rules), drop unmapped.
2. Features: multi-hot of the 4 skill columns (prefix `<Column>_<Option>`), one-hot EdLevel (`EdLevel_<value>`),
   YearsCode numeric (clip 0–50, median fill). Drop features with < 50 positives.
3. Stratified 80/20 split, `random_state=42`.
4. Baselines: majority class, random (1/k).
5. Models: LogisticRegression, RandomForest, HistGradientBoosting (+ sqrt weights). Metrics: accuracy, macro F1,
   top-3 / top-5, per-class report, confusion matrix, accuracy by YearsCode band (0–2, 3–5, 6–10, 11+), Kenya subset.
6. Save bundle (`joblib`): model, feature columns, classes, per-family skill lift (for "reasons"), metadata.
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
Present scores as "how closely your skills resemble developers in each family", never as probability of success.
