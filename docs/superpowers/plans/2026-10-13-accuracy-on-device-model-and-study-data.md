# Accuracy, on-device model and study data – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** DRAFT – awaiting approval (13 Oct 2026). Nothing below is implemented yet.

**Goal:** Make the recommendations more accurate *as delivered through the app*, run the trained model on the
phone, and collect evaluation answers from opted-in students in one cloud database – ready for Phase 2 (before 16 Nov)
and Deliverable 2 (13 Nov).

**Architecture:** The trained HistGradientBoosting model is exported from Python to a JSON file of decision trees
and evaluated by a small Kotlin class inside the app, so new matches work offline and instantly. The app's skill
lists are generated from the model's own inputs, so every survey option the model knows can be picked. A FastAPI
service on Render stores runs and feedback from students who enter a study code, in a Neon Postgres database; the phone
keeps everything in Room and syncs in the background with WorkManager.

**Tech Stack:** Kotlin 2.0.21 / XML views / Room 2.6.1 / Retrofit 2.11 + Gson / WorkManager · Python 3.12 /
scikit-learn 1.9.1 (pinned) / FastAPI / SQLAlchemy 2 + psycopg 3 · Render (free web service) · Neon (free Postgres).

**Spec:** No separate spec – the decisions are in §1 below, argued from evidence gathered on 13 Oct 2026, and the
project rules in `CLAUDE.md`, `docs/ML_PIPELINE.md` §4–7 and `docs/DESIGN_SPEC.md` apply.

---

## 1. Decisions to approve

### D1. Accuracy: fix the app's inputs first; add multi-year data only if it passes a test
Measured 13 Oct with the deployed model (HGB + sqrt weights, same split, seed 42):

| Setup | Accuracy | Macro F1 | Top-3 | DevOps F1 |
|---|---|---|---|---|
| Reported – all 142 survey skill options available | 73.0% | 0.496 | 93.7% | 0.38 |
| **What the app delivers today – only its 45 options** | **71.2%** | **0.410** | **92.0%** | **0.02** |
| Retrain on the app's 45 options only | 71.2% | 0.453 | 92.6% | 0.27 |

The app offers 16 of 42 languages, 9 of 30 databases, 8 of 42 platforms/tools and 12 of 28 frameworks. In 2025 the
"platforms" question also holds Docker, Kubernetes, Terraform, Ansible, npm and pip, none of which the app offers – so
DevOps is almost never recommended. **Decision: the app offers every option the model uses (142), generated from
the model file, most popular first.** Gain through the app: macro F1 0.410 → 0.496, top-3 92.0 → 93.7%,
DevOps becomes recommendable. Retraining on the 45 options is worse, so the app grows, not the model shrinks.

Other levers tested (added to the full 4 questions; 95% bootstrap band is about ±1.2 pts accuracy, ±0.02 macro F1):

| Lever | Accuracy | Macro F1 | Top-3 | Verdict |
|---|---|---|---|---|
| + "Which operating systems do you use for work?" | 73.9% | 0.507 | 94.4% | Rejected: gain inside the noise band; students may tick their phone's OS |
| + IDEs used (DevEnvs) | 73.3% | 0.498 | 93.7% | Rejected: no gain |
| + Stack Overflow tags / AI models / office tools | 73.1–73.7% | 0.489–0.505 | ~93.7% | Rejected: no clear gain |
| + "Which describes you?" (MainBranch) | 73.8% | 0.514 | 94.6% | Rejected: 90.5% of training rows are professionals; a student answering "I write code as part of my studies" would be read like a sysadmin or analyst – a validity problem, not a skill signal |
| Tuned HGB (lr 0.05, 600 iters, l2 1.0) | 73.1% | 0.500 | 93.6% | Rejected: noise-level (exploration found the same) |
| Juniors (≤5 yrs) weighted ×3 | 72.9% | 0.491 | 94.0% | Rejected: worse overall; mixed for 0–2 yrs (accuracy 56.4 → 54.7%, top-3 87.2 → 88.9%, only 117 rows) |

**Still worth testing: training on the 2024 survey as well** (official archive, 160 MB). The weakest families
are small (Game/Graphics has 451 rows); more rows is the remedy the data supports. Evaluated only on the same 2025
test rows. **Gate:** keep it only if macro F1 rises ≥ 0.02 and accuracy drops ≤ 0.5 pt. Either way the result is
reported. (The 2026 survey's raw data is not released yet – `index.json` lists `"data": null`. If it appears before
2 Nov, raise it with the team; switching datasets is a non-negotiable decision.)

Honest expectation: in-app accuracy ≈ 73% top-1, ≈ 94% top-3, macro F1 ≈ 0.50, possibly a little higher with 2024
data. The 0–2-year limitation will remain and must stay in the report.

### D2. Where the model runs: on the phone
| Option | For | Against |
|---|---|---|
| **On the phone (chosen)** | Works offline – the research gap is offline delivery; instant; no server in the matching path during student sessions; no cost | Model updates need a new APK; needs a parity test against Python |
| Cloud API only | Model updates without a new APK | Render free tier sleeps after 15 min and takes ~1 min to wake – the Matching screen would hang; breaks "works offline" |
| Laptop on Wi-Fi | Zero setup | Only on the same network as the laptop; unusable for evaluation |

How: export the 58 × 6 = 348 trees (21,228 nodes, ≈ 700 KB JSON, no categorical splits) plus the "reasons" lift
table; a ~100-line Kotlin evaluator sums the trees and applies softmax. A parity test proves the phone gives the same
probabilities as scikit-learn to 1e-6 on 300 recorded cases. `serve.py`'s `/recommend` stays for the D2 demo and
`/docs`, but the app no longer calls it. The demo recommender and `USE_DEMO_MODEL` are removed.

Design consequences (copy changes in `DESIGN_SPEC.md`): matching no longer needs a connection, so
- Saved: "Update my skills" is always enabled; the offline banner says matching still works offline.
- Matching error state only appears if the model file can't be read; its copy no longer mentions the internet.
- Footnote reads the training-row count from the model file instead of hard-coding it.
- The "Platforms" tab is renamed **"Tools"**, because the 2025 question includes Docker, npm, pip and so on.

### D3. Database: Room on the phone (unchanged) + Neon Postgres for study data
Room stays the source of truth on each phone (non-negotiable 5). What's missing is one place that collects the
Phase 2 answers from 20–30 students' phones. Exporting from each phone by hand loses data.

| Option | Verdict |
|---|---|
| **Neon Postgres, free plan (chosen)** | No expiry, scale-to-zero (wakes in a few hundred ms), 0.5 GB per project, 100 CU-hours per month. SQL export for analysis. Region AWS eu-central-1 (Frankfurt) |
| Render Postgres, free plan | **Rejected:** free databases are deleted 30 days after creation – it would vanish mid-evaluation |
| Firebase Firestore | Rejected: second backend and Google SDK; Retrofit + FastAPI is what ICS 3102 teaches |
| SQLite file on the server | Rejected: Render's free disk is wiped whenever the service sleeps |

**Privacy:** nothing leaves the phone unless the student enters a study code (`P01`–`P999`) given out at the session.
Only then are that student's runs and feedback sent: skills, education level, years, scores and answers. No names or
contact details are ever sent. The Welcome promise "Your answers stay on this phone" stays true for everyone else.
The consent form must say that answers go to a server in Germany under the code, and how to withdraw. Check this
with the ethics reviewer under Kenya's Data Protection Act 2019.

### D4. Where the server runs: Render free web service (Frankfurt)
Free, deploys from GitHub, HTTPS by default. It sleeps after 15 min idle and wakes in about 1 min. That's fine,
because only the background sync talks to it (90 s timeout, WorkManager retries). Free allowance: 750 instance hours
per month. **Fallback:** Azure for Students (no card, $100 credit, Container Apps free grant) if Render changes terms.
Facts checked 13 Oct 2026 on render.com/docs/free, neon.com/pricing and azure.microsoft.com/free/students.
**Needs from you:** a private GitHub repo for this project (Render deploys from it), plus Neon and Render accounts.

### D5. Owners and calendar (proposal)
| Week | Suraj (ML) | Nehemiah (app) | Khillon (research) |
|---|---|---|---|
| 13–18 Oct | Task 0, A1 | B1, B2 | Ethics application, consent form (D3 wording), code list P01–P30 |
| 19–25 Oct | A2 | B3, C3 | Questionnaire |
| 26 Oct–1 Nov | C1, C2 | C4 | Book sessions via Careers Office |
| 2–8 Nov | D2 notebook mirrors A2 | D1 end-to-end, pilot with 2–3 students | Pilot |
| 9–15 Nov | D2 submitted 13 Nov | Fixes only | Phase 2 sessions |

---

## Global Constraints
- Android: Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9 (command-line builds with `JAVA_HOME=~/.jdks/jbr-21.0.11`), compileSdk/targetSdk 35, minSdk 24, XML views + ViewBinding, **no Compose**, Room via KSP, Retrofit + Gson, coroutines/StateFlow, one shared `AppViewModel`.
- Package `ke.ac.strathmore.pathfinder`; app code in `app/src/main/java/ke/ac/strathmore/pathfinder/{data,ui}`.
- Never hardcode colours (tokens in `res/values`). Copy: sentence case, active voice, no exclamation marks, no "→" in buttons, no all-caps.
- Accessibility: 48dp targets, labelled icon buttons, state not by colour alone, respect `motionEnabled()`.
- Career labels exactly: `Web Developer`, `Data/AI`, `DevOps/Cloud`, `Systems/Embedded`, `Mobile Developer`, `Game/Graphics` (must equal `careers.json` labels and model classes).
- Skill option strings are survey wording exactly; the app gets them from the model file, never retyped.
- Python 3.12, `scikit-learn==1.9.1` pinned (the exporter reads HGB internals `_predictors`, `_baseline_prediction`). Seed 42, stratified 80/20 split – evaluation numbers must stay comparable with ML_PIPELINE §4a.
- Present scores as "how closely your skills resemble developers in each family", never as probability of success.
- Only load joblib bundles this team trained (joblib is pickle).
- Academic integrity: every task's owner must be able to explain their code; Suraj's D2 notebook re-implements Part A himself.

## Review Focus
1. A returning user's saved profile holds skills that aren't in the new catalog, such as old `Bash/Shell` runs. They must still get matches, and "Based on N skills" counts only real skills. Covered by B2 `unknownSkillsAreIgnored` and B3 `restoredProfileDropsUnknownSkills`.
2. "Supabase" exists under both Databases and Tools. Picking it once sets both model inputs and shows it as picked in both tabs. Covered by B1 `test_encode_matches_training_encoding` (Supabase case) and B2 `sharedOptionSetsBothColumns`.
3. A student changes their feedback answer after the first one has already synced. The server must end with the old answer marked deleted and the new one stored. Covered by C1 `test_soft_delete_updates_existing_feedback` and C4 `deletedFeedbackIsResentAsDeleted`.
4. The server is asleep or the phone is offline during a session, and nothing is lost. Rows stay unsynced and are retried. Covered by C4 `apiFailureLeavesRowsUnsynced`, plus the cold-server step in D1.
5. A tester's phone already has the version-1 database. The upgrade keeps runs, saved families and feedback, and gives each row an id. Covered by C3 `migrate1To2KeepsRowsAndAddsUuids`.

## File map
| File | Responsibility |
|---|---|
| `ml/features.py` (modify) | `harmonise_2024()` – map 2024 columns/options onto 2025 names |
| `ml/experiments/multiyear.py` (create) | A1 gated experiment |
| `ml/train.py` (modify) | `--extra-csv` option; writes `ml/models/pathfinder_model.joblib` |
| `ml/export_model.py` (create) | Model → app JSON, reference evaluator, parity cases, family skills |
| `ml/study_db.py` (create) | Study tables + upsert |
| `ml/study_api.py` (create) | `POST /study/sync` router |
| `ml/serve.py` (modify) | Include router; richer `/health` |
| `ml/tests/` (create) | pytest for export and study API |
| `render.yaml` (create, repo root) | Render blueprint |
| `app/src/main/assets/model/pathfinder_model.json` (generated) | Trees, inputs, lift, metadata |
| `app/src/test/resources/model_parity.json` (generated) | 300 recorded Python predictions |
| `data/OnDeviceModel.kt` (create) | Encode profile, evaluate trees, rank, reasons |
| `data/SkillCatalog.kt` (modify) | Categories from model inputs; education stays static |
| `data/Repository.kt`, `AppViewModel.kt` (modify) | Use on-device model; stamp model version / study code |
| `data/DemoRecommender.kt` (delete), `data/Api.kt` (replace by `StudyApi.kt`) | |
| `data/Database.kt` (modify) | Room v2 + migration + sync queries |
| `data/StudyPrefs.kt`, `data/StudySync.kt`, `data/SyncWorker.kt` (create) | Study code, sync logic, background worker |
| `ui/SavedFragment.kt`, `ui/MatchingFragment.kt`, `ui/SkillsFragment.kt`, `ui/MatchesAdapter.kt` (modify) | Study section, footnote, Tools tab, demo removal |

---

### Task 0: Safe starting point
Another Claude session is committing UI work on `ui-polish` in this same folder. This session's ML work is still
uncommitted there.

- [ ] **Step 1:** Read `git diff CLAUDE.md README.md docs/DESIGN_SPEC.md` first. If the other session has unfinished edits in the same files, stop and ask. Otherwise commit only this session's files on `ui-polish`. Message: `ML: train on official 2025 file, final family mapping, audit script, docs`. Files: `ml/features.py ml/train.py ml/README.md ml/check_model.py ml/train_report.txt app/src/main/assets/careers.json app/src/main/java/ke/ac/strathmore/pathfinder/data/SkillCatalog.kt app/src/main/java/ke/ac/strathmore/pathfinder/ui/MatchingFragment.kt app/src/main/res/layout/fragment_matching.xml CLAUDE.md README.md docs/`
- [ ] **Step 2:** Create a worktree on a new branch `model-integration` from that commit (superpowers:using-git-worktrees), so this plan never switches the other session's branch.
- [ ] **Step 3 (you):** Create a private GitHub repo and push `main`, `ui-polish` and `model-integration`. Render needs it in C2.

### Task A1: Multi-year training experiment (gated)
**Files:** Modify `ml/features.py`; Create `ml/experiments/multiyear.py`, `ml/tests/test_features.py`
**Interfaces:** Produces `harmonise_2024(df: pd.DataFrame) -> pd.DataFrame`. It returns the 2025 column names `SKILL_COLS`, `EdLevel`, `YearsCode` and `DevType`. 2024 `ToolsTechHaveWorkedWith` options are merged into `PlatformHaveWorkedWith`. Options absent from 2025 are dropped.

- [ ] **Step 1:** Download 2024 from `https://media.githubusercontent.com/media/StackExchange/Survey/main/packages/archive/2024/results.csv`. Expect size 159,525,875 bytes and SHA-256 `7f2c2dbf6989d00b80a7351de4bb3af4b52b21cc52d5c947891bbc4f4e5cbe49`. Save as `ml/survey_2024.csv` (gitignored).
- [ ] **Step 2: Failing tests**
```python
def test_harmonise_2024_moves_tools_into_platform():
    df = pd.DataFrame({"PlatformHaveWorkedWith": ["Amazon Web Services (AWS)"], "ToolsTechHaveWorkedWith": ["Docker;npm"], ...})
    out = harmonise_2024(df)
    assert set(out.loc[0, "PlatformHaveWorkedWith"].split(";")) == {"Amazon Web Services (AWS)", "Docker", "npm"}
def test_to_family_handles_2024_roles():
    assert to_family("Engineer, site reliability") == "DevOps/Cloud"
    assert to_family("Hardware Engineer") == "Systems/Embedded"
```
- [ ] **Step 3:** `.venv/Scripts/python -m pytest tests/test_features.py -v`. Expected: FAIL (`harmonise_2024` is not defined).
- [ ] **Step 4:** Implement `harmonise_2024`. Print the 2024 options that don't exist in 2025, and the unmapped 2024 DevTypes. Review both lists by hand.
- [ ] **Step 5:** Run the tests again. Expected: PASS.
- [ ] **Step 6:** `experiments/multiyear.py` trains on 2025-train plus all usable 2024 rows, and evaluates on the *same* 2025 test rows as `train.py`. It prints accuracy, macro F1, top-3, per-family F1 and the 0–2-year band against the 2025-only baseline (73.0 / 0.496 / 93.7). Gate: macro F1 ≥ +0.02 and accuracy ≥ −0.5 pt.
- [ ] **Step 7:** Record the result, pass or fail, in ML_PIPELINE §4 as a new row. Commit.

### Task A2: Final model, versioned artefact, rejected levers on record
**Files:** Modify `ml/train.py`, `ml/requirements.txt`, `.gitignore`, `docs/ML_PIPELINE.md`, `docs/ROADMAP.md`, `CLAUDE.md`
**Interfaces:** Produces `ml/models/pathfinder_model.joblib`. The bundle's `meta` gains `"model_version": "2026-10-<dd>-hgb-sqrt[-2024]"` and keeps `train_rows` and `csv_sha256`.

- [ ] **Step 1:** Pin `scikit-learn==1.9.1`. Add `sqlalchemy>=2.0`, `psycopg[binary]>=3.2`, `httpx>=0.27` and `pytest>=8` to `requirements.txt`.
- [ ] **Step 2:** `train.py` gets `--extra-csv survey_2024.csv`, only if A1 passed, and `--version`. Its default output becomes `models/pathfinder_model.joblib`. Add `!ml/models/*.joblib` so the deployed artefact is tracked (1–2 MB).
- [ ] **Step 3:** Run `train.py`, then `check_model.py`. Expected: the shuffled-label control equals the baselines, and the re-score equals the train report.
- [ ] **Step 4:** In ML_PIPELINE §4, add the new reference run and the D1 "levers tested" table with its numbers and verdicts. Update CLAUDE.md "Current state" and ROADMAP "Decided". Commit.

### Task B1: Exporter – model to app JSON, with a Python reference evaluator
**Files:** Create `ml/export_model.py`, `ml/tests/test_export.py`; Generate `app/src/main/assets/model/pathfinder_model.json`, `app/src/test/resources/model_parity.json`; Modify `app/src/main/assets/careers.json` (`common_skills` only)
**Interfaces:** Produces the JSON format below. B2 relies on it exactly.
```json
{ "format": 1, "model_version": "…", "classes": ["Data/AI", "…6"], "columns": ["…in model order"],
  "inputs": { "LanguageHaveWorkedWith": ["most popular first", "…"], "DatabaseHaveWorkedWith": [], "PlatformHaveWorkedWith": [], "WebframeHaveWorkedWith": [] },
  "years": { "column": "YearsCode", "min": 0, "max": 50 },
  "baseline": [6 doubles],
  "trees": [ [ { "f": [feature idx], "t": [threshold], "l": [left], "r": [right], "v": [leaf value], "leaf": [0|1] } ×6 classes ] ×iterations ],
  "lift": { "columns": ["skill columns"], "values": [[…] ×6 classes] },
  "meta": { "train_rows": 24127, "csv_sha256": "…", "accuracy": 0.73, "macro_f1": 0.496, "top3": 0.937 } }
```
Python functions are:
- `encode(model_json, skills: set[str], education: str | None, years: float) -> np.ndarray`. A skill name sets every column whose option equals it. Years are clipped to 0–50. EdLevel is set as `EdLevel_<education>`, or `EdLevel_Unknown` when it's None.
- `predict_from_json(model_json, X) -> np.ndarray`: for each class, the baseline plus the sum of the trees' leaf values, then softmax. A node goes left when `x[f] <= t`.
- `reasons_from_json(model_json, x, family, top_n=3) -> list[str]`, which mirrors `serve.reasons_for`.
- `parity_cases(model_json, bundle, n=300, seed=42) -> list[dict]`. Each case has the keys `skills`, `education`, `years`, `probabilities` and `reasons`.
- `family_skills(model_json, top_n=10) -> dict[str, list[str]]`: the skills with the highest lift among options used by at least 15% of that family.

- [ ] **Step 1: Failing tests:**
  - `test_reference_evaluator_matches_sklearn`: on 500 test rows, `np.allclose(predict_from_json(js, X), bundle["model"].predict_proba(X), atol=1e-9)`.
  - `test_encode_matches_training_encoding`: for 200 survey rows, `encode(...)` equals `build_matrix(...)` reindexed to the columns. That covers a row listing Supabase under both questions.
  - `test_inputs_cover_every_skill_column`: the options in `inputs` equal the skill columns in `columns`.
  - `test_parity_cases_include_edges`: years 0, 40, 50 and 75; every education value in the app's list; a case with 3 skills; a case with an unknown skill.
  - `test_family_skills_are_real_options`.
- [ ] **Step 2:** Run pytest. Expected: FAIL on the missing module.
- [ ] **Step 3:** Implement. The CLI is `python export_model.py --model models/pathfinder_model.joblib --csv survey_results_public.csv --app ../app`. It writes both JSON files and rewrites only `common_skills` in `careers.json`. It prints any `gap_notes` keys that are no longer in `common_skills`.
- [ ] **Step 4:** Run pytest. Expected: PASS. Commit with the generated files.

### Task B2: Kotlin `OnDeviceModel` with parity tests
**Files:** Create `app/src/main/java/ke/ac/strathmore/pathfinder/data/OnDeviceModel.kt` and `app/src/test/java/ke/ac/strathmore/pathfinder/data/OnDeviceModelTest.kt`; Modify `app/build.gradle.kts` to add `testImplementation("junit:junit:4.13.2")`.
**Interfaces:** Consumes the B1 JSON format. Produces:
```kotlin
class OnDeviceModel(json: String) {
    val version: String; val trainRows: Int; val classes: List<String>
    val inputs: Map<String, List<String>>               // column -> options, most popular first
    fun encode(skills: Set<String>, educationSurveyValue: String?, years: Int): FloatArray
    fun probabilities(x: FloatArray): DoubleArray        // same order as classes
    fun recommend(profile: Profile): List<Recommendation> // 6, score desc, score = round(p * 100), reasons <= 3
    companion object { fun load(context: Context): OnDeviceModel }  // assets/model/pathfinder_model.json
}
```
Parse with Gson into flat primitive arrays once. `recommend` resolves the education survey value via `SkillCatalog.educationById`.

- [ ] **Step 1: Failing tests.** They read the model from `File("src/main/assets/model/pathfinder_model.json")` and the fixture from `/model_parity.json`.
  - `probabilitiesMatchPython`: every case is within `1e-6` per class.
  - `rankingAndReasonsMatchPython`: the order and the reasons are equal.
  - `unknownSkillsAreIgnored`: `{"Python", "Bash/Shell"}` encodes the same as `{"Python"}`.
  - `sharedOptionSetsBothColumns`: "Supabase" sets both the Database and the Platform column.
  - `yearsAreClipped`: 75 encodes as 50.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests "*OnDeviceModelTest"`. Expected: FAIL (it doesn't compile yet).
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS. Commit.

### Task B3: App uses the on-device model and the full skill catalog
**Files:**
- Modify `data/SkillCatalog.kt`, `data/Repository.kt`, `AppViewModel.kt`, `ui/SkillsFragment.kt`, `ui/MatchingFragment.kt`, `ui/MatchesFragment.kt`, `ui/MatchesAdapter.kt`, `ui/SavedFragment.kt`, `res/values/strings.xml`, `res/layout/item_match_header.xml`, `app/build.gradle.kts`, `docs/DESIGN_SPEC.md`.
- Delete `data/DemoRecommender.kt` and the recommend part of `data/Api.kt`.
- Test: `app/src/test/.../data/SkillCatalogTest.kt`.

**Interfaces:** Consumes `OnDeviceModel`. Produces:
- `class SkillCatalog(inputs: Map<String, List<String>>)`, with `categories: List<Category>` and `fun categoryOf(skill: String): Category?`.
- `companion object { val education: List<Education>; fun educationById(id: String?): Education? }`, which keeps the current call sites.
- `Repository.model: OnDeviceModel` and `Repository.skills: SkillCatalog`.
- `Repository.recommend(profile)`, which calls `model.recommend` on `Dispatchers.Default`.

- [ ] **Step 1: Failing tests:**
  - `categoriesComeFromModelInputs`: there are 4 categories in order with keys lang, db, plat and fw. The labels are "Languages", "Databases", "Tools" and "Frameworks".
  - `restoredProfileDropsUnknownSkills`: `Profile` restored with `{"Python", "Bash/Shell"}` keeps only `{"Python"}`.
- [ ] **Step 2:** Run them. Expected: FAIL.
- [ ] **Step 3:** Implement and remove `USE_DEMO_MODEL`, the demo badge and `usingDemoModel`. Restore filters skills through the catalog. Strings change to:
  - `error_title` "PathFinder couldn't finish matching"
  - `error_body` "Something went wrong on this phone. Your profile is saved, so you won't need to fill it in again. Results from earlier runs still open."
  - `offline_banner` "You're offline. Everything here still works, including new matches."
  - The footnote becomes "Compared against %1$s developer profiles", filled from `model.trainRows`.
  - `update_offline` is removed, and "Update my skills" is always enabled.
  - Update DESIGN_SPEC §2–7 to match, and remove the 24,127 literal from `fragment_matching.xml`.
- [ ] **Step 4:** Run the tests and `assembleDebug`. Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5:** On an emulator in airplane mode, build a profile → Matching → Matches. Expected: six families, no error. Docker and Kubernetes are findable in "Tools". Commit.

### Task C1: Study database and sync endpoint (server)
**Files:** Create `ml/study_db.py`, `ml/study_api.py`, `ml/tests/test_study_api.py`; Modify `ml/serve.py`
**Interfaces:** Produces the wire contract that C4 relies on:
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
- the code must match `^P\d{2,3}$`;
- `career` must be one of the model's classes;
- at most 200 skills;
- strings at most 200 characters;
- at most 500 runs or feedback items per request.

A wrong or missing key returns 401. Tables are `study_runs` and `study_feedback`, keyed by `uuid`, with `received_at` set by the server. Upserts use the dialect's `on_conflict_do_update`, which works on both Postgres and SQLite. The database comes from `DATABASE_URL` (default `sqlite:///study.db`) and the key from `STUDY_API_KEY`. `/health` returns `ok`, `model_version`, `classes` and `train_rows`.

- [ ] **Step 1: Failing tests (TestClient with a temporary SQLite file):**
  - `test_sync_requires_key`: 401.
  - `test_sync_inserts_and_is_idempotent`: posting twice leaves one row in each table.
  - `test_soft_delete_updates_existing_feedback`.
  - `test_rejects_unknown_family_and_bad_code`: 422.
  - `test_health_reports_model_version`.
- [ ] **Step 2:** Run `.venv/Scripts/python -m pytest tests/test_study_api.py -v`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the tests. Expected: PASS. Commit.

### Task C2: Deploy – Neon and Render
**Files:** Create `render.yaml` and `ml/.python-version` (`3.12`); Modify `ml/README.md`
- [ ] **Step 1 (you):** Create a Neon project in region AWS eu-central-1 (Frankfurt) and copy the pooled connection string as `postgresql+psycopg://…?sslmode=require`.
- [ ] **Step 2:** Write `render.yaml` with:
  - a free web service in region frankfurt, `rootDir: ml`;
  - build `pip install -r requirements.txt`;
  - start `uvicorn serve:app --host 0.0.0.0 --port $PORT`;
  - env `PATHFINDER_MODEL=models/pathfinder_model.joblib`, plus `DATABASE_URL` and `STUDY_API_KEY` with `sync: false`.
- [ ] **Step 3 (you):** In Render, create the service from the blueprint, connected to the GitHub repo, and paste the two secrets.
- [ ] **Step 4: Smoke test.** `curl https://<service>.onrender.com/health` gives `"ok": true` with the right model version; it may take about a minute after sleep. A test sync with code `P00`, then a check in Neon's SQL editor, should show one row in each table. Delete the `P00` rows. Commit the README steps.

### Task C3: Room version 2 – ids, model version, study code, soft delete
**Files:**
- Modify `data/Database.kt`, `data/Repository.kt`, `AppViewModel.kt` and `app/build.gradle.kts`. The Gradle changes are the KSP argument `room.schemaLocation=$projectDir/schemas`, `androidTestImplementation` for `room-testing:2.6.1`, `androidx.test.ext:junit` and `androidx.test:runner`, and `testInstrumentationRunner`.
- Test: `app/src/androidTest/.../data/MigrationTest.kt`.

**Interfaces:**
- `RunEntity` gains `uuid: String`, `modelVersion: String?`, `participantCode: String?` and `syncedAt: Long?`.
- `FeedbackEntity` gains `uuid: String`, `runUuid: String?`, `participantCode: String?`, `deletedAt: Long?` and `syncedAt: Long?`.
- `AppDatabase.MIGRATION_1_2` adds the columns and fills `uuid` with `lower(hex(randomblob(16)))`.
- The DAO adds:
  - `unsyncedRuns(code: String): List<RunEntity>`
  - `unsyncedFeedback(code: String): List<FeedbackEntity>`
  - `markRunsSynced(uuids: List<String>, at: Long)`
  - `markFeedbackSynced(uuids: List<String>, at: Long)`
  - `softDeleteFeedback(id: Long, at: Long)`
- `AppViewModel.deleteFeedback` soft-deletes and clears `syncedAt`. New rows are stamped with `model.version` and the current study code.

- [ ] **Step 1:** Before changing the entities, set `exportSchema = true` and build once, so that `schemas/…/1.json` exists. Commit that file.
- [ ] **Step 2: Failing instrumented test.** `migrate1To2KeepsRowsAndAddsUuids` inserts a v1 run, saved family and feedback row, migrates, and asserts that every row survives with a non-empty, unique `uuid` and null `syncedAt`.
- [ ] **Step 3:** Run `./gradlew connectedDebugAndroidTest` with the emulator running. Expected: FAIL.
- [ ] **Step 4:** Implement the entities, migration and DAO.
- [ ] **Step 5:** Run the test again. Expected: PASS. Then run `assembleDebug`. Commit, including `schemas/…/2.json`.

### Task C4: Study code, sync worker and the Saved screen section
**Files:**
- Create `data/StudyPrefs.kt`, `data/StudyApi.kt`, `data/StudySync.kt`, `data/SyncWorker.kt` and `app/src/test/.../data/StudySyncTest.kt`.
- Modify `ui/SavedFragment.kt`, `res/layout/fragment_saved.xml`, `res/values/strings.xml`, `AppViewModel.kt`, `app/build.gradle.kts`, `res/xml/network_security_config.xml` and `docs/DESIGN_SPEC.md` (Saved section).

The Gradle changes are:
- the dependency `androidx.work:work-runtime-ktx:2.9.1`;
- `buildConfigField STUDY_API_URL`, the HTTPS Render URL;
- `STUDY_API_KEY`, read from `local.properties` key `pathfinder.studyKey` and empty if absent – never committed.

**Interfaces:**
- `StudyPrefs(context)`, with `var participantCode: String?` and `CODE_PATTERN = Regex("^P\\d{2,3}$")`.
- `interface StudyApi { @POST("study/sync") suspend fun sync(@Header("X-PathFinder-Key") key: String, @Body body: SyncRequest): SyncResponse }`. It uses the C1 wire contract, with Gson `@SerializedName` for snake_case and OkHttp `callTimeout(90, SECONDS)`.
- `StudySync(dao: PathFinderDao, api: StudyApi, key: String)`, with `suspend fun syncPending(code: String): Boolean`. It returns true when nothing is left unsynced.
- `SyncWorker : CoroutineWorker` returns `Result.retry()` on failure. Its `companion object { fun enqueue(context: Context) }` uses unique work `"study-sync"`, `NetworkType.CONNECTED` and exponential backoff.
- Enqueue after saving a run, after recording or deleting feedback, on app start, and on joining the study.

- [ ] **Step 1: Failing JVM tests (fake DAO and API):**
  - `sendsOnlyUnsyncedRowsForTheCode`.
  - `marksAcceptedRowsSynced`.
  - `deletedFeedbackIsResentAsDeleted`.
  - `apiFailureLeavesRowsUnsynced`: an IOException leaves the rows unsynced and returns false.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests "*StudySyncTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement. The Saved screen gets a study section, styled with existing tokens and `PF.*` styles.

  Before joining:
  - "Taking part in the PathFinder study?"
  - Text button "Enter study code", which opens a dialog:
    - title "Join the study";
    - field hint "Study code, for example P07";
    - body "Your skills, matches and feedback answers will be sent to the PathFinder team under this code. Your name and contact details are never sent.";
    - buttons "Join study" and "Cancel";
    - error "Use the code the PathFinder team gave you, like P07".

  After joining:
  - "Study code %1$s. Your answers are shared with the PathFinder team."
  - Button "Stop sharing". It clears the code; rows already sent stay on the server, and withdrawal goes through the team as the consent form explains.
- [ ] **Step 4:** Run the tests and `assembleDebug`. Expected: PASS. Commit.

### Task D1: End-to-end check and docs
**Files:** Modify `README.md`, `CLAUDE.md`, `docs/ML_PIPELINE.md` §7 (API contract: the app runs the model on the phone; `/study/sync` is added) and `docs/ROADMAP.md`.
- [ ] **Step 1:** On the emulator and one real phone:
  - airplane mode → new match works;
  - join with `P00` → give feedback → back online → row in Neon within a few minutes;
  - change the answer → the old row has `deleted = true`;
  - let Render sleep for 20 min → new feedback still arrives;
  - upgrade over an old v1 install → history kept;
  - walk every screen at 100% and 130% text, and with animations off.
- [ ] **Step 2:** Delete the `P00` rows. Update the docs, then commit.
- [ ] **Step 3:** Hand ML_PIPELINE §4 and `ml/README.md` to Suraj, whose D2 notebook mirrors A1–A2.

---

## Not in this plan
- Free-text "Tell us more" in feedback (the mixed-methods open decision) – a small follow-up once the team decides.
- Back-stack issue after "Update my skills" for returning users (noted 13 Oct) – separate fix.
- Updating the model without a new APK (the server could serve model files later) – future work.
- Switching to the 2026 survey – needs a team decision under non-negotiable 1.
