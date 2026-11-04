# Accuracy, remote model API and study data – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** DRAFT v2 – awaiting approval (13 Oct 2026). v1 (on-device model) is replaced: the product owner wants
the model hosted remotely. Nothing below is implemented yet except where marked done.

**Goal:** Make recommendations more accurate *as delivered through the app*, serve the model from a remote API the app
calls, and collect evaluation answers from opted-in students in one cloud database – ready for Phase 2 (before
16 Nov) and Deliverable 2 (13 Nov).

**Architecture:**
- **Model:** retrained on the 2023, 2024 and 2025 Stack Overflow surveys, using every skill question any of those
  years asked. A question a year didn't ask is "missing", which HistGradientBoosting handles natively.
- **API:** a FastAPI service on Azure App Service (always on, South Africa North) serves `/recommend`. The Android
  app calls it with Retrofit and caches results in Room, so earlier results open offline.
- **App skills:** the skill lists come from a catalog file generated from the model, so the app offers exactly what
  the model knows.
- **Study data:** students who enter a study code have their runs and feedback synced in the background (WorkManager)
  to Azure Database for PostgreSQL.

**Tech Stack:** Kotlin 2.0.21 / XML views / Room 2.6.1 / Retrofit 2.11 + Gson / WorkManager · Python 3.12 /
scikit-learn 1.9.1 / FastAPI + gunicorn / SQLAlchemy 2 + psycopg 3 · Azure for Students: App Service B1 Linux and
PostgreSQL Flexible Server B1MS · GitHub Actions.

**Spec:** No separate spec. The decisions are in §1, argued from experiments and checks run on 13 Oct 2026. The
project rules in `CLAUDE.md`, `docs/ML_PIPELINE.md` §4–7 and `docs/DESIGN_SPEC.md` apply.

---

## 1. Decisions to approve

### D1. Accuracy – three levers that work, measured
All numbers use the deployed model type (HGB + square-root class weights), seed 42, a stratified 80/20 split, and
the same test rows within each comparison.

**Lever 1 – the app must offer every option the model knows (largest, certain gain).** The app shows 45 of 142 skill
options. Among the missing ones are Docker, Kubernetes and Terraform, which sit in the 2025 "platforms" question.

| 2025 test rows | Accuracy | Macro F1 | Top-3 | DevOps F1 |
|---|---|---|---|---|
| All options available (reported figure) | 73.0% | 0.496 | 93.7% | 0.38 |
| **What the app delivers today (45 options)** | **71.2%** | **0.410** | **92.0%** | **0.02** |

DevOps is almost never recommended today. Fix: generate the app's skill lists from the model (Task B1).

**Lever 2 – add the 2023 and 2024 surveys (official archive, same single-choice role question).** The training set
grows from 24,127 to about 129,000 rows. Game/Graphics goes from 451 to 2,023 rows, Mobile from 1,391 to 6,009, and
DevOps from 1,974 to 8,082.

| Training data, 2025 questions only (2025 test rows) | Accuracy | Macro F1 | Top-3 | 0–2 yrs top-3 |
|---|---|---|---|---|
| 2025 only | 73.0% | 0.496 | 93.7% | 87.2% |
| + 2024 + 2023 | 72.9% | 0.510 | 94.1% | 85.5% |
| + 2024 + 2023, older years weighted 0.5 | **73.3%** | **0.513** | **94.1%** | **89.7%** |

**Lever 3 – ask what 2025 stopped asking: game engines and libraries.** 2023 and 2024 asked about Unity, Unreal and
Godot (tools question) and about libraries such as pandas, NumPy, TensorFlow, PyTorch, Flutter, React Native and
.NET. 2025 dropped both. The model is trained on all three years with "not asked that year" as missing. It is scored
on held-out **2024** respondents, the only test rows that have these answers – and closest to an app that asks
everything. The majority baseline on these rows is ≈ 72.1%.

| Model, scored on held-out 2024 rows | Accuracy | Macro F1 | Top-3 | 0–2 yrs accuracy (n=277) | Game F1 | Data/AI F1 |
|---|---|---|---|---|---|---|
| 2025 only, 2025 questions | 77.0% | 0.560 | 96.4% | 74.0% | 0.35 | 0.56 |
| 2023–25, 2025 questions | 77.1% | 0.578 | 96.7% | 77.6% | 0.38 | 0.58 |
| **2023–25, all questions** | **78.3%** | **0.615** | **97.4%** | **80.9%** | **0.52** | **0.63** |

On 2025 rows, which have no engine or library answers, the all-questions model is level: 72.6% / 0.499 / 93.7%.

**Decision:**
- Train on 2023–2025 with all questions.
- The app asks about engines (in the Tools tab) and libraries (in the Frameworks tab).
- Task A1 chooses the older-year weight, 1.0 or 0.5, by a two-part gate:
  - on 2024 test rows, macro F1 must be at least 0.02 above the 2025-only model;
  - on 2025 test rows, accuracy must be no more than 0.5 pt below it.
- If no all-questions variant passes, fall back to "2023–25, 2025 questions, older ×0.5".
- Both test sets are reported, each with its own baseline.

**Tested and rejected** (2025 data, all 4 questions; the 95% bootstrap band is ±1.2 pts accuracy and ±0.02 macro F1):

| Lever | Accuracy | Macro F1 | Verdict |
|---|---|---|---|
| + operating systems question | 73.9% | 0.507 | Gain inside the noise band; students may tick their phone's OS |
| + IDEs / Stack Overflow tags / AI models / office tools | 73.1–73.7% | 0.489–0.505 | No clear gain |
| + "Which describes you?" (MainBranch) | 73.8% | 0.514 | Validity problem: 90.5% of rows are professionals. A student choosing "I write code as part of my studies" would be read as a sysadmin or analyst |
| Tuned HGB (lr 0.05, 600 iterations) | 73.1% | 0.500 | Noise level |
| Juniors weighted ×3 | 72.9% | 0.491 | Worse overall; mixed for 0–2 years |
| Retrain on the app's 45 options only | 71.2% | 0.453 | Worse than giving the app all options |

**Other datasets:** see D1b. **Realistic expectation:** through the app, about 73–78% top-1, 94–97% top-3 and macro
F1 0.50–0.61, depending on how fully students answer. The 0–2-year band improves but stays the weakest; report it.

### D1b. Other datasets considered (survey of publisher sources, 13 Oct 2026)
The test for training data is strict: person-level rows that combine a **role label** with Stack Overflow's
**technology vocabulary**. Only Stack Overflow's own earlier surveys pass it.

| Dataset | Use | Why |
|---|---|---|
| **Stack Overflow 2023 + 2024** (official archive, ODbL) | **Training – adopted** (D1 levers 2–3) | Same single-choice role question and skill questions; adds game-engine and library questions |
| **Stack Overflow 2021 + 2022** (official archive, ODbL) | **Training – stretch variant in A1** | Same column names. The role question is multi-select, so keep only respondents whose roles all map to one family (this favours specialists). 2022 has 1,837 game/graphics and 7,634 mobile ticks and 270 Kenyans. Kept only if it adds ≥ 0.01 macro F1 on the 2024 test rows without hurting 2025 |
| **Stack Overflow 2026** (results published 6 Oct 2026; raw data "in a few weeks") | **External test set – A2 step** | A newer year never seen in training is the strongest check that the model generalises. If the data lands before 6 Nov, score the final model on it and report it. Never train on it this semester |
| **O\*NET 31.0 Technology Skills** (US Dept of Labor, CC BY 4.0) | **Complement – optional Task E1** | Per occupation, which technologies are "Hot" or "In demand", from US job postings. It can order "Skills to build next" by demand – a first step towards Godwin's job-market request (US signal, say so). Families map to SOC codes 15-1254, 15-2051, 15-1244, 17-2061 and 15-1255.01; Mobile sits inside 15-1252 |
| ESCO v1.2.1 + Kenya's KeSCO 2022 (labourmarket.go.ke) | Complement – report only | ISCO-08 codes link our families to Kenya's official occupation list; cite it in the report |
| GitHub Innovation Graph – Kenya (CC0) | Complement – report only | What Kenyan developers use (languages and topics) – context for the local-relevance discussion, not demand |
| asaniczka 1.3M LinkedIn Jobs & Skills 2024 (ODC-By) | Not now | Skills extracted automatically (noisy), mostly US/UK/CA/AU, and scraped from LinkedIn (a terms-of-service grey area) |
| Kaggle ML & DS Survey 2022 | Reject | Mostly data roles and no web-framework question – would shift labels towards Data/AI |
| Python Developers Survey 2024 | Reject | Everyone uses Python, which distorts its signal; licence not stated |
| JetBrains Developer Ecosystem 2021–24 | Reject | The role question is multi-select and generic (same problem found in 2025); 2024 is CC BY-NC-SA |
| HackerRank 2018, State of JS 2025, DORA, Octoverse, GitLab, SlashData, GDC/IGDA | Reject | The role is seniority, not specialisation; or a single-technology population; or no respondent-level data published |
| Kenyan job postings (Techmap feed, World Bank 60k-ad study, KLMIS, BrighterMonday/Fuzu/MyJobMag) | Future work | No free licensable dataset: Techmap costs $2,400 a year, the World Bank published its report but not the data, KLMIS is aggregates only, and scraping the job boards carries ToS and ethics risk |

### D2. Where the model runs – remote API on Azure App Service (always on)
The product owner has chosen remote hosting. The server is now on the path of every match, so cold starts matter.

| Host (checked 13 Oct 2026) | Cold start | Cost | Verdict |
|---|---|---|---|
| **Azure App Service B1 Linux, Always On, South Africa North** | None | $13.14 a month from the Azure for Students $100 credit, no card. About $40 to the end of the semester | **Chosen.** Closest region to Nairobi, one platform with the database |
| Azure Container Apps, min 1 replica | None | Idle rates plus a container registry | More moving parts than App Service for no benefit here |
| Render free | About 1 min after 15 min idle | Free | Rejected – the Matching screen would hang |
| Koyeb free | Sleeps after 1 h; 0.1 vCPU, 512 MB | Free (1 service, Frankfurt) | Fallback only |
| Google Cloud Run | Seconds | Free tier, but needs a billing account with a card | Rejected – card |
| On the phone | – | – | Not wanted by the product owner |

App behaviour stays the original Draft 3 design:
- New matches need a connection.
- Results, saved families and history open offline from Room.
- The Matching error state "PathFinder couldn't connect" with "Try again" / "Open earlier results" is unchanged.
- Timeouts: 15 s to connect, 30 s to read.

**Deploy:** a GitHub Actions workflow deploys `ml/` to the App Service. The model artefact is versioned in
`ml/models/`. The server takes model updates without a new APK.

**Azure account (confirmed 13 Oct 2026):** Nehemiah's Azure for Students subscription is active and signs in with his
Strathmore Microsoft account. Sign-in details are deliberately **not** recorded here.
- Nehemiah signs in himself with `az login` (a browser window opens).
- Agents only run `az` commands in that signed-in session. They never type, store or ask for the password.
- GitHub Actions deploys with a publish profile kept as a repo secret, never with a personal password.

### D3. Database – Room on the phone + Azure Database for PostgreSQL for study data
| Option | Verdict |
|---|---|
| **Azure Database for PostgreSQL Flexible Server, Burstable B1MS (chosen)** | Free with Azure for Students: 750 h/month for 12 months, 32 GB storage, 32 GB backup. Same region as the API |
| Neon Postgres, free plan | Fallback if the Azure region or quota blocks us: 0.5 GB, scale-to-zero, Frankfurt |
| Render Postgres, free plan | Rejected – deleted 30 days after creation |
| Firestore | Rejected – a second backend and SDK |
| SQLite on the server | Rejected – not durable across App Service restarts and scale events |

Room stays the source of truth on the phone (non-negotiable 5).

### D4. Privacy
- **Matching:** the profile (skills, education level, years) goes to the API over HTTPS. It is used and discarded.
  The API never stores or logs request bodies, and App Service HTTP logging stays off.
- **Study data:** only students who enter a study code (`P00`–`P99`, handed out at the session; `P00` is the test
  code) have their runs and feedback stored, under that code, in the Postgres database in South Africa North. No names
  or contact details are ever sent.
- **Copy change:** the Welcome note "Your answers stay on this phone" is no longer true. It becomes "Takes about a
  minute. Your answers are sent securely to work out your matches and aren't stored."
- **Consent and ethics:** the consent form must say where the data goes and how to withdraw. Khillon checks it with
  the ethics reviewer under Kenya's Data Protection Act 2019.

### D5. Repository and the other Claude session (done 13 Oct)
- **Repository:** private `https://github.com/Miah-J/PathFinder`.
  - `main` is the handoff as received.
  - `ui-polish` holds the other session's UI work plus this session's ML commit `206852e`.
  - Both are pushed with upstream tracking.
- **Rules agreed with the other session:**
  - Nobody switches branches in `D:\Projects\PathFinder`.
  - New work happens in worktrees.
  - Send a message before touching `ml/*`, `data/*.kt`, `AppViewModel.kt`, `SavedFragment.kt`, `strings.xml` or `careers.json`.
- **Colour roles** (from the other session's dark-mode work): `pf_primary` is for fills only. Text, icons and lines
  use `pf_accent`. Content on blue uses `pf_on_primary*`. Dark values live in `res/values-night/`.
- **This plan's branch:** `model-integration`, in a worktree at `D:\Projects\PathFinder-worktrees\model-integration`.
  Fetch and rebase on `ui-polish`, then open a PR into `ui-polish`.

### D6. Owners and calendar (proposal)
| Week | Suraj (ML + API) | Nehemiah (app + infra) | Khillon (research) |
|---|---|---|---|
| 13–18 Oct | A1 | Task 0, C2 (`az login`, provision, deploy current API), C3 | Ethics application, consent form (D4 wording), codes P01–P30 |
| 19–25 Oct | A2, B2 | B1, B3 | Questionnaire |
| 26 Oct–1 Nov | C1 | C4, redeploy | Book sessions via the Careers Office |
| 2–8 Nov | D2 notebook mirrors A1–A2 | D1 end-to-end, pilot with 2–3 students | Pilot |
| 9–15 Nov | D2 submitted 13 Nov | Fixes only | Phase 2 sessions |

---

## Global Constraints
- **Secrets never go in the repo, the plan, chat or code.** That covers passwords, publish profiles, `DATABASE_URL`
  and `STUDY_API_KEY`. They live only in App Service settings, GitHub repo secrets (`gh secret set`) or the gitignored
  `local.properties`. Agents never type or ask for account passwords; humans sign in themselves.
- **Android:**
  - Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9 (command-line builds with `JAVA_HOME=~/.jdks/jbr-21.0.11`).
  - compileSdk/targetSdk 35, minSdk 24.
  - XML views + ViewBinding, **no Compose**. Room via KSP, Retrofit + Gson, coroutines/StateFlow, one shared `AppViewModel`.
- Package `ke.ac.strathmore.pathfinder`.
- **Colours:** use the colour roles from D5; never hardcode a colour.
- **Copy:** sentence case, active voice, no exclamation marks, no "→" in buttons, no all-caps.
- **Accessibility:** 48dp targets, labelled icon buttons, state not shown by colour alone, respect `motionEnabled()`.
- **Career labels**, exactly: `Web Developer`, `Data/AI`, `DevOps/Cloud`, `Systems/Embedded`, `Mobile Developer`,
  `Game/Graphics`. They must equal the `careers.json` labels and the model classes.
- **Option strings** are survey wording exactly, using the most recent year's spelling. The app reads them from the
  generated catalog and never retypes them.
- **Python:** 3.12, with `scikit-learn==1.9.1` pinned.
- **Evaluation:** seed 42 and stratified 80/20 splits per year. Report the 2025 and 2024 test sets each with its own
  baseline.
- **Scores** are presented as "how closely your skills resemble developers in each family", never as a probability of
  success.
- **Model files:** only load joblib bundles this team trained (joblib is pickle).
- **Academic integrity:** each task's owner must be able to explain their code. Suraj's D2 notebook re-implements
  A1–A2 himself.

## Review Focus
1. The API is unreachable or slow during a session. Matching must show the error state, the profile must be kept,
   "Try again" must work and earlier results must still open. Covered by B3 `serverErrorSurfacesAsFailure` and
   `timeoutSurfacesAsFailure`, plus the D1 step.
2. A returning user's saved profile holds options the new catalog doesn't have (for example the old `Bash/Shell`).
   They must still get matches; the API reports the option as ignored and the app drops it on restore. Covered by B2
   `test_unknown_options_are_reported_not_fatal` and B3 `restoredProfileDropsUnknownSkills`.
3. One option name exists under two questions (`Supabase` is under Databases and Tools). It must be sent under every
   question that has it. Covered by B1 `test_option_columns_cover_shared_names` and B3 `sharedOptionSentUnderEveryColumn`.
4. A student changes their feedback answer after it has already synced. The server must end with the old answer marked
   deleted and the new one stored. Covered by C1 `test_soft_delete_updates_existing_feedback` and C4
   `deletedFeedbackIsResentAsDeleted`.
5. A tester's phone already has the version-1 database. The upgrade must keep runs, saved families and feedback.
   Covered by C3 `migrate1To2KeepsRowsAndAddsUuids`.

## File map
| File | Responsibility |
|---|---|
| `ml/features.py` (modify) | Multi-year loading, harmonising and the all-questions matrix with "not asked" = NaN |
| `ml/experiments/all_questions.py` (create) | A1 gated comparison |
| `ml/experiments/prototypes/*.py` (committed with this plan) | Scripts that produced the D1 numbers – reproducible evidence, not production code |
| `ml/onet_demand.py` (optional E1) | O\*NET in-demand flags → `careers.json` |
| `ml/train.py`, `ml/check_model.py` (modify) | Train on 2023–25; audit both test sets; write `ml/models/pathfinder_model.joblib` |
| `ml/export_catalog.py` (create) | Model → `skill_catalog.json`; regenerate `careers.json` `common_skills` |
| `ml/serve.py` (modify) | `/recommend` v2, `/health`; includes the study router |
| `ml/study_db.py`, `ml/study_api.py` (create) | Study tables and upsert; `POST /study/sync` |
| `ml/tests/` (create) | pytest for features, catalog, API and study sync |
| `.github/workflows/deploy-api.yml` (create) | Deploy `ml/` to App Service |
| `app/src/main/assets/skill_catalog.json` (generated) | Categories → options → model columns, model version, training rows |
| `data/SkillCatalog.kt`, `data/Api.kt`, `data/Repository.kt`, `AppViewModel.kt` (modify) | Catalog from file, request v2, model version stored |
| `data/DemoRecommender.kt` (delete) | |
| `data/Database.kt` (modify) | Room v2, migration and sync queries |
| `data/StudyPrefs.kt`, `data/StudyApi.kt`, `data/StudySync.kt`, `data/SyncWorker.kt` (create) | Study code, sync logic, worker |
| `ui/SkillsFragment.kt`, `ui/MatchingFragment.kt`, `ui/MatchesAdapter.kt`, `ui/SavedFragment.kt`, `ui/WelcomeFragment.kt` layout, `res/values/strings.xml` (modify) | Tabs, footnote, demo removal, study section, Welcome copy |

---

### Task 0: Repository and worktree
- [x] **Done 13 Oct:** this session's ML work was committed as `206852e`. The private repo `Miah-J/PathFinder` was
  created and `main` and `ui-polish` were pushed. The other session confirmed the rules in D5.
- [ ] **Step 1:** Create the worktree `D:\Projects\PathFinder-worktrees\model-integration` on new branch
  `model-integration` from `origin/ui-polish` (superpowers:using-git-worktrees). Copy `local.properties` into it, then
  push the branch.
- [ ] **Step 2:** Message the other session with the branch name and the files this plan touches.

### Task A1: All-questions, multi-year training (gated)
**Files:** Modify `ml/features.py`; Create `ml/experiments/all_questions.py`, `ml/tests/test_features.py`
**Interfaces:** Produces the following in `features.py`:
- `QUESTION_COLS = SKILL_COLS + ["MiscTechHaveWorkedWith"]`.
- `load_survey(path: str, year: int) -> tuple[pd.DataFrame, dict[str, set[str]]]`. It returns the usable rows with a
  `family` and `year` column, plus the options asked that year per question. 2023/2024 `ToolsTechHaveWorkedWith` is
  folded into `PlatformHaveWorkedWith`, and EdLevel "Something else" becomes "Other (please specify):".
- `build_all_questions_matrix(df, asked: dict[int, dict[str, set[str]]], columns: list[str] | None = None) -> pd.DataFrame`.
  It produces 0/1 for options asked in a row's year and NaN otherwise. Option names are matched case-insensitively and
  keep the most recent year's spelling. With `columns` given (serve time), it reindexes.
- `to_family` also excludes "Developer, AI" (2024), the predecessor of the excluded 2025 "Developer, AI apps or physical AI".

Data files (gitignored, official archive):
| File | Size (bytes) | SHA-256 |
|---|---|---|
| `ml/survey_2024.csv` | 159,525,875 | `7f2c2dbf…cbe49` |
| `ml/survey_2023.csv` | 158,626,799 | `828874a3…410c` |

Both are already downloaded on Nehemiah's machine. `ml/README.md` gets the URLs and full hashes.

- [ ] **Step 1: Failing tests:**
  - `test_tools_fold_into_platform`.
  - `test_not_asked_is_nan_and_unticked_is_zero`: on a 2025 row, `MiscTechHaveWorkedWith_Pandas` is NaN; on a 2024
    row without pandas it is 0.
  - `test_edlevel_something_else_maps_to_2025_wording`.
  - `test_to_family_excludes_developer_ai`, plus `to_family("Engineer, site reliability") == "DevOps/Cloud"` and
    `to_family("Hardware Engineer") == "Systems/Embedded"`.
- [ ] **Step 2:** Run `.venv/Scripts/python -m pytest tests/test_features.py -v`. Expected: FAIL.
- [ ] **Step 3:** Implement. The working prototypes that produced the D1 numbers are committed in
  `ml/experiments/prototypes/` (`union_vocab.py`, `multiyear.py`, `accuracy_levers.py`).
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** `experiments/all_questions.py` compares four variants on the 2025 and 2024 test rows:
  - A, 2025-only;
  - B, 2023–25 with 2025 questions, older ×0.5;
  - C1, all questions with older ×1.0;
  - C0.5, all questions with older ×0.5.

  It prints accuracy, macro F1, top-3, per-family F1 and the 0–2-year band, with each test set's majority baseline.
  It applies the D1 gate and prints the winner.
- [ ] **Step 5b (stretch – only if Step 5 is done by 18 Oct):** variant D is the winner plus the 2021–2022 rows.
  - Download from the same archive and record size and SHA-256.
  - The role question is multi-select in these years, so keep only respondents whose DevType answers all map to one
    family. Test: `test_multiselect_keeps_single_family_only`.
  - Adopt D only if it adds ≥ 0.01 macro F1 on the 2024 test rows and keeps 2025 accuracy within 0.5 pt.
- [ ] **Step 6:** Record every variant's row in ML_PIPELINE §4 and commit.

### Task A2: Final model, audit, versioned artefact
**Files:** Modify `ml/train.py`, `ml/check_model.py`, `ml/requirements.txt`, `.gitignore`, `ml/README.md`, `docs/ML_PIPELINE.md` (§2 data, §4, §5 mapping incl. 2023/2024 roles, §7 contract), `docs/ROADMAP.md`, `CLAUDE.md`
**Interfaces:** Produces `ml/models/pathfinder_model.joblib`. Its bundle keys:
- `model`, `columns`, `classes`, `years_median`, `lift`, `asked`;
- `option_counts`: {column: {option: count}}, used for popularity order;
- `meta`: `model_version` (e.g. `"2026-10-20-hgb-sqrt-2023-25-allq"`), `train_rows`, per-file `csv_sha256` and the
  metrics for both test sets.

- [ ] **Step 1:** Pin `scikit-learn==1.9.1`. Add `gunicorn>=23`, `sqlalchemy>=2.0`, `psycopg[binary]>=3.2`,
  `httpx>=0.27` and `pytest>=8`. Add `!ml/models/*.joblib` to `.gitignore`.
- [ ] **Step 2:** `train.py --csv survey_results_public.csv --extra-csv survey_2024.csv survey_2023.csv --older-weight <A1 winner> --version <v>`
  uses the A1 functions and the winning variant.
- [ ] **Step 3:** `check_model.py` runs on both test sets. Expected: the shuffled-label control equals the baselines,
  the re-score equals the train report, and the bootstrap intervals are printed.
- [ ] **Step 3b (only if the Stack Overflow 2026 raw data is in the archive before 6 Nov):** score the final model on
  all usable 2026 rows. Encode them as "asked" for the questions 2026 asked and NaN for the rest. Report accuracy,
  macro F1 and top-3 against the 2026 majority baseline as an *external, later-year* test. Never train on 2026.
- [ ] **Step 4:** Update the docs:
  - ML_PIPELINE: the new reference run, the D1 tables, D1b, and the 2023/2024 role mapping;
  - CLAUDE.md non-negotiable 1: proposed change "2025 + 2023–2024 surveys" – **needs your OK**, which approving this
    plan gives;
  - ROADMAP.
- [ ] **Step 5:** Commit.

### Task B1: Skill catalog generated from the model
**Files:** Create `ml/export_catalog.py`, `ml/tests/test_catalog.py`; Generate `app/src/main/assets/skill_catalog.json`; Modify `app/src/main/assets/careers.json` (`common_skills` only)
**Interfaces:** Produces the format B3 relies on:
```json
{ "model_version": "…", "train_rows": 104500,
  "categories": [
    { "key": "lang", "options": [ { "name": "JavaScript", "aliases": ["js"], "columns": ["LanguageHaveWorkedWith"] },
                                  { "name": "Bash/Shell (all shells)", "label": "Bash/Shell", "aliases": ["bash", "shell"], "columns": ["LanguageHaveWorkedWith"] }, "…most popular first" ] },
    { "key": "db",   "options": [ { "name": "Supabase", "columns": ["DatabaseHaveWorkedWith", "PlatformHaveWorkedWith"] }, "…" ] },
    { "key": "plat", "options": [ "…platforms, tools, game engines (PlatformHaveWorkedWith)" ] },
    { "key": "fw",   "options": [ "…web frameworks and libraries (WebframeHaveWorkedWith, MiscTechHaveWorkedWith)" ] } ] }
```
- A name under two questions is listed once, in the first category that has it, with every column it belongs to.
- `name` is always the exact survey string, and it is what the app sends.
- `label` (optional, ≤ 24 characters) is a short display label for long survey names such as "Amazon Web Services
  (AWS)" → "AWS".
- `aliases` are search terms such as "js", "postgres" and "k8s".
- Labels and aliases come from a hand-maintained `ml/catalog_labels.json` (create it), keyed by survey name.
- `common_skills` per family is the top 10 by lift among options used by at least 15% of that family.

- [ ] **Step 1: Failing tests:**
  - `test_catalog_covers_every_skill_column`: every model skill column appears exactly once as a (name, column) pair.
  - `test_option_columns_cover_shared_names`: Supabase has both columns.
  - `test_labels_and_aliases_reference_real_options`: every key in `catalog_labels.json` is a catalog name.
  - `test_labels_are_short`: 24 characters or fewer.
  - `test_aliases_are_unique`: no alias points at two options.
  - `test_categories_popular_first`.
  - `test_careers_labels_equal_model_classes`.
  - `test_common_skills_are_catalog_options`.
- [ ] **Step 2:** Run pytest. Expected: FAIL.
- [ ] **Step 3:** Implement `python export_catalog.py --model models/pathfinder_model.joblib --app ../app`. It prints
  any `gap_notes` keys that dropped out of `common_skills`.
- [ ] **Step 4:** Run pytest. Expected: PASS. Commit with the generated files.

### Task B2: API v2 – `/recommend` and `/health`
**Files:** Modify `ml/serve.py`; Create `ml/tests/test_api.py`
**Interfaces:** Produces the contract B3 relies on:
```
POST /recommend
{ "answers": { "LanguageHaveWorkedWith": [], "DatabaseHaveWorkedWith": [], "PlatformHaveWorkedWith": [],
               "WebframeHaveWorkedWith": [], "MiscTechHaveWorkedWith": [], "EdLevel": ["…"] },
  "years_code": 1 }
200 → { "model_version": "…", "recommendations": [ { "career": "Data/AI", "match_score": 64.2, "reasons": ["Python"] } ×6, sorted ],
        "ignored": ["Bash/Shell"] }
GET /health → { "ok": true, "model_version": "…", "classes": […6], "train_rows": 104500 }
```
- App requests are encoded with every option "asked": 0 or 1, never NaN.
- A missing EdLevel becomes `EdLevel_Unknown`, and years are clipped to 0–50.
- Unknown option names go to `ignored`; they are never an error.
- Validation returns 422 for more than 300 options, strings over 200 characters, or years outside 0–60.
- No request body is ever logged.

- [ ] **Step 1: Failing tests (TestClient):**
  - `test_recommend_returns_six_sorted_families`.
  - `test_unknown_options_are_reported_not_fatal`.
  - `test_encode_request_sets_expected_columns`: Supabase in both columns, a library under MiscTech, years 75 → 50,
    EdLevel "Other (please specify):".
  - `test_missing_education_uses_unknown`.
  - `test_health_reports_version_and_train_rows`.
  - `test_rejects_oversized_request`.
- [ ] **Step 2:** Run pytest. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run pytest. Expected: PASS. Commit.

### Task B3: App calls the remote model with the full catalog
**Files:**
- Modify `data/SkillCatalog.kt`, `data/Api.kt`, `data/Repository.kt`, `AppViewModel.kt`, `ui/SkillsFragment.kt`,
  `ui/MatchingFragment.kt`, `ui/MatchesFragment.kt`, `ui/MatchesAdapter.kt`, `ui/SavedFragment.kt`,
  `res/values/strings.xml`, `res/layout/item_match_header.xml`, `res/layout/fragment_matching.xml`,
  `app/build.gradle.kts` and `docs/DESIGN_SPEC.md`.
- Delete `data/DemoRecommender.kt`.
- Tests: `app/src/test/.../data/SkillCatalogTest.kt` and `RecommendClientTest.kt`.

The Gradle changes are:
- `testImplementation` `junit:junit:4.13.2` and `com.squareup.okhttp3:mockwebserver:3.14.9` (matches Retrofit 2.11's OkHttp);
- `API_BASE_URL` read from `local.properties` `pathfinder.apiBaseUrl`, defaulting to `https://<app-name>.azurewebsites.net/`;
- `USE_DEMO_MODEL` removed.

**Interfaces:**
- Consumes the B1 JSON, the B2 contract, and C3's `RunEntity.modelVersion`.
- `data class SkillOption(val name: String, val label: String, val aliases: List<String>, val columns: List<String>)`.
  `label` defaults to `name`.
- `class SkillCatalog(json: String)` has:
  - `categories: List<Category>`, each with `key`, `label` and `options: List<SkillOption>`, most popular first;
  - `fun option(name: String): SkillOption?`;
  - `fun search(query: String): List<SkillOption>`, a case-insensitive match on name, label or alias, popular first;
  - `val trainRows: Int` and `val modelVersion: String`.
- `companion object` keeps `education` and `educationById(id: String?)`, so current call sites still work. It adds
  `fun visibleOptions(options: List<SkillOption>, picked: Set<String>, expanded: Boolean, limit: Int = 20): List<SkillOption>`.
  When collapsed, it returns the first `limit` options plus any picked option beyond them, in popularity order.
- `fun Profile.toRequest(catalog: SkillCatalog): RecommendRequest`.
- `Repository.recommend(profile): RecommendResult(modelVersion: String, recommendations: List<Recommendation>)`.
- OkHttp `connectTimeout(15s)` and `readTimeout(30s)`.

- [ ] **Step 1: Failing JVM tests:**
  - `categoriesComeFromCatalogFile`: 4 categories with the labels "Languages", "Databases", "Tools" and "Frameworks".
  - `searchMatchesAliases`: "js" finds JavaScript, "postgres" finds PostgreSQL, and "AWS" finds "Amazon Web Services (AWS)".
  - `visibleOptionsKeepPickedPastCut`: a picked option at popularity rank 45 shows when collapsed; with `expanded` all show.
  - `chipLabelIsShortButValueIsSurveyString`: "Bash/Shell (all shells)" has label "Bash/Shell", and the request carries the full name.
  - `restoredProfileDropsUnknownSkills`.
  - `sharedOptionSentUnderEveryColumn`.
  - `requestHasAllFiveQuestionKeysAndEdLevel`.
  - `parsesAndSortsRecommendations`: MockWebServer returns an unsorted list and the client sorts it.
  - `serverErrorSurfacesAsFailure`: HTTP 500.
  - `timeoutSurfacesAsFailure`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement and apply the copy changes.

  Skills screen:
  - Each tab shows `visibleOptions(...)`, then a text button "Show all %1$d languages" (or databases, tools,
    frameworks) in `Widget.PF.Button.Text`, which uses `pf_accent`.
  - Search runs across all tabs through `catalog.search`. It shows the first 20 matches plus "Show all %1$d matches".
  - Chips display `label`, and the picks tray uses `label` too. The "n picked" counts stay.
  - This keeps `renderChips()` to about 20 views per keystroke instead of 60 or more.

  Other changes:
  - the "Platforms" tab becomes **"Tools"**, and "Frameworks" also holds libraries;
  - remove the demo badge and the demo footnote;
  - the footnote becomes "Compared against %1$s developer profiles", filled from `catalog.trainRows`, and the literal
    is removed from `fragment_matching.xml`;
  - Welcome note: "Takes about a minute. Your answers are sent securely to work out your matches and aren't stored."
  - mirror all of it in DESIGN_SPEC: Screens › Welcome (the note), › Skills (Tools tab, show-all, aliases, short
    labels) and › Matching (footnote).
- [ ] **Step 4:** Run the tests and `assembleDebug`. Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5:** Check against the deployed API from C2 on an emulator:
  - a profile with Unity and C# ranks Game/Graphics in the top 3;
  - in airplane mode, Matching shows "PathFinder couldn't connect", and "Open earlier results" works.
- [ ] **Step 6:** Commit.

### Task C1: Study database and sync endpoint
**Files:** Create `ml/study_db.py`, `ml/study_api.py`, `ml/tests/test_study_api.py`; Modify `ml/serve.py`
**Interfaces:** Produces the wire contract C4 relies on:
```
POST /study/sync   header X-PathFinder-Key: <STUDY_API_KEY>
{ "participant_code": "P07",
  "runs": [ { "uuid": "…", "created_at": 1760000000000, "model_version": "…", "education": "…", "years": 2,
              "skills": ["Python"], "results": [ { "career": "Data/AI", "score": 64 } ] } ],
  "feedback": [ { "uuid": "…", "run_uuid": "…", "career": "Data/AI", "fits": false, "reason": "…",
                  "created_at": 1760000000000, "deleted": false } ] }
200 → { "accepted_runs": ["uuid"], "accepted_feedback": ["uuid"] }
```
Validation (422 if it fails):
- the code must match `^P\d{2}$` (`P00` to `P99`: the `participant_code` column is `VARCHAR(3)`);
- `career` must be one of the classes;
- at most 300 skills;
- strings at most 200 characters;
- at most 500 items per request.

A wrong or missing key returns 401. Tables `study_runs` and `study_feedback` are keyed by `uuid`, with `received_at`
set by the server. Upserts use the dialect's `on_conflict_do_update`, which works on both Postgres and SQLite. The
database comes from `DATABASE_URL` (default `sqlite:///study.db`) and the key from `STUDY_API_KEY`.

- [ ] **Step 1: Failing tests:**
  - `test_sync_requires_key`.
  - `test_sync_inserts_and_is_idempotent`.
  - `test_soft_delete_updates_existing_feedback`.
  - `test_rejects_unknown_family_and_bad_code`.
- [ ] **Step 2:** Run pytest. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run pytest. Expected: PASS. Commit.

### Task C2: Azure – API, database and deploy pipeline
**Files:** Create `.github/workflows/deploy-api.yml`, `ml/startup.sh`; Modify `ml/README.md`
- [x] **Azure for Students subscription active** (Nehemiah, confirmed 13 Oct 2026).
- [ ] **Step 1 (Nehemiah):** Install the Azure CLI if needed (`winget install -e --id Microsoft.AzureCLI`) and run
  `az login` yourself – the browser sign-in and two-step check are yours. Then the agent runs
  `az account show --query "{name:name, state:state}"` and lists the policy's allowed regions with
  `az policy assignment list --query "[].parameters.listOfAllowedLocations.value" -o json`.
  Prefer **South Africa North**, then the closest allowed region.
- [ ] **Step 2:** Provision with the Azure CLI, all in one resource group `pathfinder-rg`:
  - App Service plan B1 Linux and a Python 3.12 web app, with Always On, HTTPS only and HTTP logging off.
  - Startup command: `gunicorn -w 2 -k uvicorn.workers.UvicornWorker --timeout 120 -b 0.0.0.0:8000 serve:app`.
  - App settings: `SCM_DO_BUILD_DURING_DEPLOYMENT=true`, `PATHFINDER_MODEL=models/pathfinder_model.joblib`,
    `DATABASE_URL` and `STUDY_API_KEY`.
  - PostgreSQL Flexible Server B1MS with the free offer applied, 32 GB, firewall "allow Azure services", database
    `pathfinder`.
  - A cost alert at $15 a month on the subscription.
- [ ] **Step 3:** Write `deploy-api.yml`. It runs on `workflow_dispatch` and on push to `main` under `ml/**`, zips
  `ml/` without data files and uses `azure/webapps-deploy@v3` with the secret `AZURE_WEBAPP_PUBLISH_PROFILE`. The
  publish profile is downloaded with the CLI and stored as a repo secret with `gh secret set`, never committed.
- [ ] **Step 4: Smoke test.**
  - `curl https://<app>.azurewebsites.net/health` returns `"ok": true` with the right model version.
  - A `/recommend` from Nairobi takes under 1 s.
  - A test sync with code `P00` writes one row to each table (check with `psql`). Delete the `P00` rows afterwards.
- [ ] **Step 5:** Commit. Put the app URL in `local.properties` and the README, never in a secret file.

### Task C3: Room version 2 – ids, model version, study code, soft delete
**Files:**
- Modify `data/Database.kt`, `data/Repository.kt`, `AppViewModel.kt` and `app/build.gradle.kts`. The Gradle changes
  are the KSP argument `room.schemaLocation=$projectDir/schemas`, `androidTestImplementation` for
  `androidx.room:room-testing:2.6.1`, `androidx.test.ext:junit:1.2.1` and `androidx.test:runner:1.6.2`, and
  `testInstrumentationRunner`.
- Test: `app/src/androidTest/.../data/MigrationTest.kt`.

**Interfaces:**
- `RunEntity` gains `uuid: String`, `modelVersion: String?`, `participantCode: String?` and `syncedAt: Long?`.
- `FeedbackEntity` gains `uuid: String`, `runUuid: String?`, `participantCode: String?`, `deletedAt: Long?` and `syncedAt: Long?`.
- `AppDatabase.MIGRATION_1_2` fills `uuid` with `lower(hex(randomblob(16)))`.
- The DAO adds:
  - `unsyncedRuns(code: String): List<RunEntity>`
  - `unsyncedFeedback(code: String): List<FeedbackEntity>`
  - `markRunsSynced(uuids: List<String>, at: Long)`
  - `markFeedbackSynced(uuids: List<String>, at: Long)`
  - `softDeleteFeedback(id: Long, at: Long)`
- `AppViewModel.deleteFeedback` soft-deletes.

- [ ] **Step 1:** Before changing the entities, set `exportSchema = true` and build once to produce `schemas/…/1.json`. Commit it.
- [ ] **Step 2: Failing instrumented test.** `migrate1To2KeepsRowsAndAddsUuids` checks that every row survives with
  a unique, non-empty `uuid` and a null `syncedAt`.
- [ ] **Step 3:** Run `./gradlew connectedDebugAndroidTest` with the emulator running. Expected: FAIL.
- [ ] **Step 4:** Implement.
- [ ] **Step 5:** Run the test again. Expected: PASS. Then run `assembleDebug`. Commit, including `schemas/…/2.json`.

### Task C4: Study code, sync worker, Saved screen section
**Files:**
- Create `data/StudyPrefs.kt`, `data/StudyApi.kt`, `data/StudySync.kt`, `data/SyncWorker.kt` and `app/src/test/.../data/StudySyncTest.kt`.
- Modify `ui/SavedFragment.kt`, `res/layout/fragment_saved.xml`, `res/values/strings.xml`, `AppViewModel.kt`,
  `app/build.gradle.kts` and `docs/DESIGN_SPEC.md`.

The Gradle changes are:
- the dependency `androidx.work:work-runtime-ktx:2.9.1`;
- `STUDY_API_KEY` read from `local.properties` `pathfinder.studyKey`, empty if absent and never committed.

**Interfaces:**
- `StudyPrefs(context)`, with `var participantCode: String?` and `CODE_PATTERN = Regex("^P\\d{2}$")`.
- `StudyApi`, a Retrofit interface following the C1 contract on the same base URL.
- `StudySync(dao: PathFinderDao, api: StudyApi, key: String)`, with `suspend fun syncPending(code: String): Boolean`.
- `SyncWorker : CoroutineWorker`, with `companion object { fun enqueue(context: Context) }`. It uses unique work
  `"study-sync"`, `NetworkType.CONNECTED` and exponential backoff.
- Enqueue after saving a run, after recording or deleting feedback, on app start, and on joining the study.

- [ ] **Step 1: Failing JVM tests:**
  - `sendsOnlyUnsyncedRowsForTheCode`.
  - `marksAcceptedRowsSynced`.
  - `deletedFeedbackIsResentAsDeleted`.
  - `apiFailureLeavesRowsUnsynced`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests "*StudySyncTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement. The Saved screen gets a study section, using the D5 colour roles.

  Styling:
  - The section uses `bg_card_outline`, a `PF.Title` heading and a `Widget.PF.Button.Secondary` button, matching the
    rest of Saved.
  - The dialog uses `MaterialAlertDialogBuilder` with a new `ThemeOverlay.PF.AlertDialog`, set as
    `materialAlertDialogTheme` in the theme. Its positive and negative buttons use `Widget.PF.Button.Text`, which uses
    `pf_accent`. This matters because the default `colorPrimary` button text is about 3:1 on the dark dialog surface
    and fails AA.
  - Check contrast in light and dark.

  Before joining:
  - "Taking part in the PathFinder study?"
  - Text button "Enter study code", which opens a dialog:
    - title "Join the study";
    - field hint "Study code, for example P07";
    - body "Your skills, matches and feedback answers will be stored by the PathFinder team under this code. Your name and contact details are never sent.";
    - buttons "Join study" and "Cancel";
    - error "Use the code the PathFinder team gave you, like P07".

  After joining:
  - "Study code %1$s. Your answers are shared with the PathFinder team."
  - Button "Stop sharing".
- [ ] **Step 4:** Run the tests and `assembleDebug`. Expected: PASS. Commit.

### Task D1: End-to-end check, docs, merge
**Files:** Modify `README.md`, `CLAUDE.md`, `docs/ML_PIPELINE.md` §7, `docs/ROADMAP.md`
- [ ] **Step 1:** Run these checks on the emulator and one real phone, against the Azure API:
  - matches work;
  - airplane mode → error state, and earlier results open;
  - join with `P00` → feedback → the row appears in Postgres within a few minutes;
  - change the answer → the old row has `deleted = true`;
  - stop the web app → the feedback queues and arrives after a restart;
  - upgrade over a v1 install → history kept;
  - every screen at 100% and 130% text, in light and dark mode, and with animations off. On the emulator:
    - `adb shell cmd uimode night yes` (and `no` afterwards);
    - `adb shell settings put system font_scale 1.3` (then `1.0`);
    - `adb shell settings put global window_animation_scale 0`, and the same for `transition_animation_scale` and
      `animator_duration_scale` (then `1`).
- [ ] **Step 2:** Delete the `P00` rows. Update the docs.
- [ ] **Step 3:** Fetch and rebase on `origin/ui-polish`, run the full test suite, and open a PR into `ui-polish`
  (`gh pr create`). Message the other session.
- [ ] **Step 4:** Hand the ML_PIPELINE §4 and `ml/README.md` material to Suraj for the D2 notebook.

---

### Task E1 (optional, only after D1 and before 6 Nov): in-demand flags for "Skills to build next" from O\*NET
**Files:** Create `ml/onet_demand.py`, `ml/tests/test_onet.py`; Modify `app/src/main/assets/careers.json` (new optional `in_demand` list per family), `ui/FamilyFragment.kt`, `res/values/strings.xml`, `docs/DESIGN_SPEC.md`
**Interfaces:**
- `onet_demand.py --onet "Technology Skills.txt"` uses O\*NET 31.0, CC BY 4.0, saved as `ml/onet/` (gitignored).
- It maps each family to SOC codes:
  - Web 15-1254.00
  - Data/AI 15-2051.00 and .01
  - DevOps/Cloud 15-1244.00 and 15-1299.08
  - Systems/Embedded 17-2061.00
  - Game/Graphics 15-1255.01
  - Mobile 15-1252.00
- It writes `in_demand` = the catalog options that O\*NET flags as Hot or In Demand for those codes. Names are matched
  through a small hand-checked alias table, e.g. "Amazon Web Services (AWS)" ↔ "Amazon Web Services AWS software".
- In the app, a "Skills to build next" row whose skill is in `in_demand` gets the small label "In demand in US job
  ads". Attribution "Includes O\*NET 31.0 data (CC BY 4.0)" is added to the README and the report.
- [ ] **Step 1: Failing tests:** `test_in_demand_are_catalog_options` and `test_alias_table_has_no_unmatched_entries`.
- [ ] **Step 2:** Run pytest. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run pytest. Expected: PASS.
- [ ] **Step 5:** Check that the app builds. Commit.

---

## Not in this plan
- Free-text "Tell us more" in feedback (the mixed-methods decision) – a follow-up once decided.
- Back-stack issue after "Update my skills" for returning users – separate fix.
- Weighting matches by **Kenyan** job demand (Godwin's request): no licensable Kenyan postings data exists (D1b).
  Future work; a Kenya-specific step would be the team collecting a small, consented sample of local ads.
- Training on the 2026 survey – this semester it is only a test set (A2 Step 3b). Switching training data later is a
  team decision under non-negotiable 1.
