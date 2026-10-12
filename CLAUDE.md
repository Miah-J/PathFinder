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
- **ML:** Python, pandas, scikit-learn (HistGradientBoostingClassifier), joblib, FastAPI + uvicorn.
- Package: `ke.ac.strathmore.pathfinder`. App code in `app/src/main/java/ke/ac/strathmore/pathfinder/{data,ui}`.
- Design tokens in `res/values/{colors,styles,themes}.xml`, dark values in `res/values-night/`. Never hardcode new
  colours; add tokens. Use `pf_primary` only for fills behind white content (`pf_on_primary*`); text, icons and route
  lines on screens or cards use `pf_accent`. Role table: `docs/DESIGN_SPEC.md` › Tokens.
- Copy: plain sentence case, active voice, no exclamation marks, no "→" in button text, no all-caps labels.
- Accessibility floor: 48dp touch targets, labelled icon buttons, state not shown by colour alone,
  respect "remove animations" (see `motionEnabled()` in `ui/Ui.kt`).

## Current state (as of 13 Oct 2026)
- The app **builds and runs** (`gradlew installDebug`, Gradle 8.9 wrapper included). From the command line use
  **JDK 17–21** (e.g. `JAVA_HOME` = Eclipse Adoptium 21); Android Studio's bundled JBR 25 is too new for Gradle 8.9.
- 13 Oct UI pass brought every screen in line with `docs/design-reference/`: DM Sans inside Material components
  (theme `textAppearance*` slots), blue-tinted card shadows (`PF.Elevated`, tint in `values-v28`), press feedback
  (`animator/press_scale*`), haptics (`tick()` / `confirm()` in `ui/Ui.kt`), reference radio/segmented control/search,
  haloed route stops, the Matches trunk-grow reveal, and the edge-to-edge Career family hero.
  Verified on an emulator at 100% and 130% text size, and with animations turned off.
- Dark mode follows the system setting; DM Sans is v4 with a real SemiBold; adaptive launcher icon with a
  themed-icon layer. Git: `main` = handoff as received, `ui-polish` = the UI work on top.
- App runs on a **demo recommender** (`BuildConfig.USE_DEMO_MODEL = true`, in `app/build.gradle.kts`).
  The real model is served by `ml/serve.py`. Set the flag to `false` to call it.
- **Model trained (13 Oct)** with `ml/train.py` on the official survey file: HGB + sqrt weights, 73.0% accuracy,
  0.496 macro F1, 93.7% top-3 vs 68.9% baseline (ML_PIPELINE §4a). `ml/.venv` (Python 3.12), the CSV and
  `pathfinder_model.joblib` are local and gitignored – rebuild them with `ml/README.md`. `serve.py` checked over HTTP.
  For Deliverable 2, Suraj still mirrors the steps in his own notebook in `SemProject_MLEngine` and must get the same
  numbers. §4c exploratory figures are history only; §4b has the robustness checks (`ml/check_model.py`).

## Non-negotiable decisions (don't change without asking)
1. Dataset: **Stack Overflow Annual Developer Survey 2025**, official file (`survey_results_public.csv`, 49,191 × 172;
   the Kaggle copy used for D1 is 49,123 × 170), target **DevType** grouped into **6 career families**: Web Developer,
   Data/AI, DevOps/Cloud, Systems/Embedded, Mobile Developer, Game/Graphics. 30,159 usable rows. Architect, QA/test,
   security, DBA, "AI apps or physical AI" and applied scientist are excluded (see ML doc §5 for why).
2. Model: **HistGradientBoostingClassifier with square-root dampened class weights.** Report **top-3 accuracy**
   as the headline plus accuracy, macro F1, majority baseline, and accuracy by experience band.
3. App inputs = model features: languages, databases, platforms, web frameworks (survey option names, exact strings),
   education level, years coding. Do not add inputs the model has no column for.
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
python train.py --csv path/to/survey_results_public.csv --out pathfinder_model.joblib
uvicorn serve:app --host 0.0.0.0 --port 8000        # emulator reaches it at http://10.0.2.2:8000/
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
