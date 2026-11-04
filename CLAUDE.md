# PathFinder – Claude Code project memory

Read this file first. Deeper detail lives in `docs/` (linked below). Keep this file up to date when decisions change.

## What this is
**PathFinder — An AI Career Recommendation System.** An Android app that takes a user's technical skills,
education level and years coding, and recommends the **technology career families** that best match,
with results cached on the phone so they work offline.

- Team (Strathmore University, BSc Computer Science, Year 3, group of 3):
  - **Khillon Jayesh Makwana (183870)** – stakeholder engagement and research
  - **Suraj Kumar Menariya (193428)** – machine learning model and data
  - **Nehemiah Joel Wanjala (191608)** – mobile application
- Cross-unit capstone: **ICS 3202 Artificial Intelligence** (lecturer: Vikiru), **ICS 3102 Mobile Application Development**,
  and **Research Methodology** (BICS team assessments).
- Stakeholder: **Godwin, Careers Office Administrator, Strathmore University** (Academia pillar). Has agreed to help
  evaluate sample recommendations and find student evaluators through university channels.

## Repository layout
```
PathFinder/                 <- Android Studio project root (open this folder)
├─ CLAUDE.md                <- you are here
├─ README.md                <- how to open/run the app, API contract
├─ app/                     <- Android app (Kotlin, XML views)
├─ ml/                      <- training + FastAPI serving scripts (Python)
└─ docs/
   ├─ PROJECT_CONTEXT.md    <- problem, research gap, design, stakeholder, literature, academic rules
   ├─ ML_PIPELINE.md        <- dataset decision, every experiment result, training spec, API contract
   ├─ DESIGN_SPEC.md        <- Draft 3 "route map" UI/UX spec: tokens, type, components, screens, states, copy
   ├─ ROADMAP.md            <- deadlines, status, open decisions, next tasks
   └─ design-reference/     <- original Draft 3 HTML artboards (source of truth for look and copy)
```

## Stack and conventions
- **Android:** Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, compileSdk/targetSdk 35, minSdk 24.
  XML views + ViewBinding, Navigation Component (single activity, fragments), RecyclerView, Room (KSP), Retrofit + Gson,
  coroutines/StateFlow. One shared `AppViewModel` via `activityViewModels()`.
  This matches the ICS 3102 labs (RecyclerView wk5, Navigation, Retrofit wk11, Room wk12) — **do not switch to Compose**.
- **ML:** Python 3.12, pandas, scikit-learn 1.9.1 (pinned; HistGradientBoostingClassifier), joblib, FastAPI + uvicorn.
- Package: `ke.ac.strathmore.pathfinder`. App code in `app/src/main/java/ke/ac/strathmore/pathfinder/{data,ui}`.
- Design tokens in `res/values/{colors,styles,themes}.xml`, dark values in `res/values-night/`. Never hardcode new
  colours; add tokens. Use `pf_primary` only for fills behind white content (`pf_on_primary*`); text, icons and route
  lines on screens or cards use `pf_accent`. Role table: `docs/DESIGN_SPEC.md` › Tokens.
- Copy: plain sentence case, active voice, no exclamation marks, no "→" in button text, no all-caps labels.
- Accessibility floor: 48dp touch targets, labelled icon buttons, state not shown by colour alone,
  respect "remove animations" (see `motionEnabled()` in `ui/Motion.kt`).

## Current state (as of 4 Nov 2026)
- The app **builds and runs** (`gradlew installDebug`, Gradle 8.9 wrapper included). From the command line use
  **JDK 17–21** (e.g. `JAVA_HOME` = Eclipse Adoptium 21); Android Studio's bundled JBR 25 is too new for Gradle 8.9.
- 13 Oct UI pass brought every screen in line with `docs/design-reference/`: DM Sans inside Material components
  (theme `textAppearance*` slots), blue-tinted card shadows (`PF.Elevated`, tint in `values-v28`), press feedback
  (`animator/press_scale*`), haptics (`View.feel(Feel)` in `ui/Haptics.kt`), reference radio/segmented control/search,
  haloed route stops, the Matches trunk-grow reveal, and the edge-to-edge Career family hero.
  Verified on an emulator at 100% and 130% text size, and with animations turned off.
- **UI and motion plan** (`docs/superpowers/plans/2026-10-13-world-class-ui-and-motion.md`, worked on branch
  `ui-world-class`). Durations, curves and springs come from `ui/Motion.kt`; the three XML selector fades mirror
  `EFFECT` and are switched off in code when animations are removed, and the XML press animators follow the system
  animator scale. Every haptic goes through `View.feel(Feel)` in `ui/Haptics.kt` (the earlier `tick()` and `confirm()`
  are gone); with "remove animations" on, screens show their final state at once and keep their haptics and
  announcements. Screens change with Material shared axis and fade-through transitions that predictive back can scrub.
  Scores explain themselves (a lead line and a "What does this score mean?" sheet, calibrated from `calibration.json`).
  Matches, "Why it fits you" and the share summary describe the run that produced them, not answers edited since
  (draft and run profile are kept apart in `SavedStateHandle`). One `RouteDecoration` draws the Matches route, and
  Welcome draws six equal routes (`RouteMapView`). Matching is now the loading state of Matches, and the route draws
  itself when results arrive. Profile shows the answers with "Update my matches", and Matches offers the same in a
  banner once the answers change. Screens that lead to a match wake the API (`GET /health`), a failed model call is
  tried once more, and the error copy depends on whether the phone is online. Merged and frozen as **0.4.0** on 4 Nov
  (versionCode 2, PR #4 merged `ui-world-class` into `ui-polish`, local tag `phase2-ui-freeze`). Welcome opens on every
  start; a returning user sees "See my matches" (ROADMAP, Decided, 4 Nov). Device checks run on the user's Galaxy
  SM-A566B since 4 Nov (`adb install -r`, data kept, settings put back): frame timing is smooth (picking skills 4.5%
  janky, p99 18 ms; the Matches reveal 0.9%, p99 17 ms; scrolling 1.3%), and the two findings (an "&" starting a line at
  200%, status icons over the Career family buttons) are fixed. On 5 Nov, on the 0.5.0 build, the user walked the
  TalkBack and haptics checklist (all 25 steps right), and over a USB cable the offline Saved screen, the error state at
  200% and a match right after airplane mode went off all passed. The Android 9/10 snackbar
  check needs an API 28/29 emulator image the user approves, not the phone.
  `docs/DESIGN_SPEC.md` "Motion" lists what shipped.
- **Study build (0.5.0, 7 Nov)** on branch `study-ui` (plan `docs/superpowers/plans/2026-11-04-profile-saved-and-study-build.md`):
  Profile (status row instead of a disabled button, tappable answer rows, every pick in place, About PathFinder and a
  study sync line), Saved (latest scores on saved families, earlier runs in a sheet, timeline movement, an edge pass) and
  the two layout fixes. Lanes built on their own worktrees; the controller session reviews and merges, then the
  participant build with the study key.
- Dark mode follows the system setting; DM Sans is v4 with a real SemiBold; adaptive launcher icon with a
  themed-icon layer. Git: `main` = handoff as received, `ui-polish` = the UI work on top.
- The app calls the model API on **Azure** (`https://pathfinder-api-ke.azurewebsites.net/`, App Service B1, South Africa
  North) by default. `pathfinder.apiBaseUrl` in `local.properties` points a build at a local server instead. The demo
  recommender is removed: new matches need a connection, earlier results open offline from Room. Hosting, redeploys and
  costs: `ml/README.md` ("Azure deploy").
- **Study sync (Phase 2):** a student who enters a study code (`P00` to `P99`; `P00` is the test code) on Profile has later
  runs and "does this match feel right?" answers queued in Room and sent in the background (WorkManager) to
  `POST /study/sync`, stored in Azure PostgreSQL. Only builds made with `pathfinder.studyKey` in `local.properties` show
  it. Contract: ML_PIPELINE §7. Session checklist: README ("Running a study session").
- **Model trained (13 Oct)** with `ml/train.py` on the official 2025, 2024 and 2023 surveys, every technology question
  any of them asked: HGB + sqrt weights, version `2026-10-13-hgb-sqrt-2023-25-allq`. Scored on two held-out sets, each
  with its own majority baseline: 2025 rows 72.6% accuracy, 0.499 macro F1, 93.7% top-3 vs 68.9%; 2024 rows 78.3%,
  0.615, 97.4% vs 72.1% (ML_PIPELINE §4d–4e). The artefact `ml/models/pathfinder_model.joblib` (1.8 MB) is committed;
  `ml/.venv` (Python 3.12) and the survey CSVs are local and gitignored – rebuild them with `ml/README.md`.
  `ml/serve.py` (API v2, ML_PIPELINE §7) serves this bundle: `GET /health` and `POST /recommend`.
  For Deliverable 2, Suraj still mirrors the steps in his own notebook in `SemProject_MLEngine` and must get the same
  numbers. §4c exploratory figures are history only; §4e has the robustness checks (`ml/check_model.py`).

## Non-negotiable decisions (don't change without asking)
1. Dataset: **Stack Overflow Annual Developer Survey 2025 plus the 2024 and 2023 surveys** (widened from 2025 only on
   13 Oct 2026, with the accuracy plan), official files from the `StackExchange/Survey` archive (2025
   `survey_results_public.csv`, 49,191 × 172; `survey_2024.csv`; `survey_2023.csv`; the Kaggle copy used for D1 is
   49,123 × 170). Target **DevType** grouped into **6 career families**: Web Developer, Data/AI, DevOps/Cloud,
   Systems/Embedded, Mobile Developer, Game/Graphics. 30,159 usable rows in 2025, 135,234 across the three years.
   The model learns from every technology question any of those years asked; a question a year did not ask is missing,
   not "no". Architect, QA/test, security, DBA, "AI apps or physical AI" (2024: "Developer, AI") and applied scientist
   are excluded (see ML doc §5 for why). 2021–22 were tested and not adopted; 2026 is never trained on (ML doc §4d, §3b).
2. Model: **HistGradientBoostingClassifier with square-root dampened class weights.** Report **top-3 accuracy**
   as the headline plus accuracy, macro F1, majority baseline, and accuracy by experience band.
3. App inputs = model features: languages, databases, platforms (including tools and game engines), web frameworks and
   libraries (survey option names, exact strings), education level, years coding. Do not add inputs the model has no
   column for.
4. Career family labels returned by the API must equal the `label` values in `app/src/main/assets/careers.json`.
5. Offline: results, saved families, run history and feedback live in Room.
6. Population: students, recent graduates and working developers in tech (Kenya). Model is weakest for low-experience
   users — this is a reported limitation, not something to hide.

## Common commands
```bash
# Android (from project root, Windows: gradlew.bat)
./gradlew assembleDebug
./gradlew installDebug

# ML (from ml/)
python -m venv .venv && .venv/Scripts/activate      # Windows; use source .venv/bin/activate on macOS/Linux
pip install -r requirements.txt
python train.py --csv survey_results_public.csv --extra-csv survey_2024.csv survey_2023.csv \
    --questions all --older-weight 1.0 --version 2026-10-13-hgb-sqrt-2023-25-allq   # writes models/pathfinder_model.joblib
python check_model.py                               # audits the saved model on both test sets
# After a retrain (ml/README.md, step 3): regenerate the app's files, update the pins, test, commit
python export_catalog.py --model models/pathfinder_model.joblib --app ../app   # skill_catalog.json, common_skills
python onet_demand.py --onet "onet/Software Skills.txt" --app ../app           # in_demand, if O*NET is downloaded
#   then set the version and train-row pins in tests/test_api.py, run pytest, commit, and rebuild the APK if
#   skill_catalog.json changed (a new version always changes it)
python -m pytest                                    # unit tests
uvicorn serve:app --host 0.0.0.0 --port 8000        # local dev only: set pathfinder.apiBaseUrl=http://10.0.2.2:8000/
```

## Academic integrity
Course outline (ICS 3202, class conduct clause 6) treats direct use of generative-AI content as a serious offence.
Code and docs here are scaffolding; the team must understand, run and own everything, rewrite report text in their
own words, and declare AI use as the Week 5 guidance requires. When writing prose for submission, help the user
draft — don't hand over final text to paste unchanged.

## More detail
- Research and academic context: @docs/PROJECT_CONTEXT.md
- ML pipeline and results: @docs/ML_PIPELINE.md
- UI/UX spec: @docs/DESIGN_SPEC.md
- Deadlines, open decisions, next tasks: @docs/ROADMAP.md
