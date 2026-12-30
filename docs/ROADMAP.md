# Roadmap, deadlines, status, open decisions

The coursework and the student study are over. The deadlines, the 4 Nov snapshot and the task list below are kept as a
record; current work is under "Where things stand".

## Deadlines (Aug–Nov 2026 semester)
| When | What | Status (4 Nov 2026) |
|---|---|---|
| 2 Oct | ICS 3202 Deliverable 1 – dataset identification and exploration notebook (`<Dataset>_Exploration.ipynb`), GitHub repo **`SemProject_MLEngine`** (public), link on e-learning | Should be done – confirm |
| 28 Sep – 6 Oct | CATs | – |
| Research Methodology | Assessment 1 (problem statement presentation + one-page brief) | Done |
| Research Methodology | Design Clinic brief + 90-second pitch | Done |
| Week 11 / Week 12 (early Nov) | Retrofit lab / Room lab (ICS 3102) | App already uses both |
| 1 Nov | UI freeze for the Phase 2 build (UI and motion plan: B1 to B5 must land, B6 to B9 may slip to after the evaluation) | Frozen as 0.4.0 on 4 Nov (versionCode 2; PR #4 merged `ui-world-class` into `ui-polish`; local tag `phase2-ui-freeze`) |
| 7 Nov | Participant build 0.5.0 (Profile, Saved and the layout fixes) | In progress (4 Nov): layout fixes merged into `study-ui`; Profile and Saved built and in review |
| by 13 Nov | ICS 3202 Deliverable 2 – model selection and implementation progress check (7%) | To do |
| mid Nov (before 16 Nov) | Phase 2 user evaluation with 20–30 Strathmore students via Careers Office | To do |
| 16–25 Nov | ICS 3202 Deliverable 3 – results presentation (10%) | To do |

D1 rules from the lecturer: explore the dataset **as is** (no dropped rows/columns – that's cleaning, later).
Answers prepared: 49,123 rows × 170 columns; dtypes 119 object, 50 float64, 1 int64 (ResponseId); not complete
(4,381,372 missing cells, 52.47%); df_sample = first 15 + last 20 rows (35 × 170).
Kaggle source used: `kagglehub.dataset_download("edoardogalli/stack-overflow-annual-developer-survey-2025")`
(community re-upload; original source is the official Stack Overflow survey site — say so).
Model work from D2 on uses the **official file** (49,191 × 172, StackExchange/Survey archive) – the Kaggle copy is
68 responses and 2 columns short. Keep the D1 figures as they were, labelled "Kaggle copy"; see ML_PIPELINE §2.

## Where things stand (22 Dec 2026)
- **Two versions of the app** come from one code base (`FEATURES.md`, "Two versions of the app"). The study version (0.5.0)
  is finished and frozen. The play version (1.0.0) is meant for Google Play.
- **Play version, done:** matching on the phone with no internet permission, two calibrated models trained on 2023 to
  2026 (`MODEL_CARD.md`), a colour and stop shape per family, live scores and suggestions on Skills, Interests, the
  family pager, the route planner, Compare, Journey (the run history as a chart, in Compose), target SDK 36, a shrunk release build, speed budgets (`QUALITY.md`),
  and tests that run on every pull request.
- **Play version, next:** a share card and widget, a motion pass, large screens, higher contrast
  and Kiswahili.
- **Google Play (23 Dec):** the privacy screen with "Delete everything", release signing and the store listing are done
  (`docs/store/README.md`). It has its final app id and version, 1.0.0. Next: the signing key, then a signed APK on
  GitHub Releases. Play follows later, with the closed test it asks of new personal accounts.

## Snapshot, 4 Nov 2026
Hosting update, after this snapshot: the API and the study database moved from Azure to Render (https://pathfinder-xwsf.onrender.com/) when the
Azure student credit ran out. The app now calls Render by default, and the Azure API stays up as a backup.
The accuracy, remote model and study data work
has its tasks A1 to C4 and E1 (the O\*NET in-demand labels) built, reviewed and merged on branch `model-integration`
and from there into `ui-polish`, and the API is live on Azure (https://pathfinder-api-ke.azurewebsites.net/). The app calls it by default; the demo
recommender is gone. The UI and motion plan shipped as 0.4.0 on 4 Nov (PR #4 into `ui-polish`, tag
`phase2-ui-freeze`). Work now runs on `study-ui` towards the 0.5.0 participant build on 7 Nov: Profile (a status row
instead of a disabled button, tappable answer rows, every pick in place, About PathFinder), Saved (latest scores on
saved families, earlier runs in a sheet, movement on the timeline, an edge pass) and two layout fixes from the phone
check (merged). Remaining:
- End-to-end check with a real phone against the Azure API (the plan's D1: matches, airplane mode, joining with `P00`,
  changed answers, a stopped server, upgrading over a version 1 install, text size, dark mode, animations off). The
  first phone pass (4 Nov) covered a live match, Saved, Career family, feedback, Profile and 200% text; joining with
  `P00`, a stopped server and the upgrade path are still to do, on the 0.5.0 build.
- The first run of the deploy workflow (`.github/workflows/deploy-api.yml`) after the merge to `main`; it only works
  once the file is on `main`.
- Confirm in Azure Cost analysis, after a day, that the free B1ms offer covers the PostgreSQL server.
- Ethics clearance and the consent form for student participants.
- The Deliverable 2 notebook, mirroring ML_PIPELINE §4 and `ml/README.md`.

## Next tasks (suggested order)
1. **Build the Android app.** ~~Gradle wrapper, `assembleDebug`, compile fixes~~ – done, builds (13 Oct). Still to do:
   walk every screen and state on an emulator and a real phone against the Azure API (empty, loading, error, offline,
   saved, feedback, share, study card).
2. **UI and motion plan** (worked on branch
   `ui-world-class`). Merged: the motion tokens, springs and haptics, Material transitions with predictive back, scores
   that explain themselves, results tied to the run that made them, the large-text floor (A0 to A5); the route
   decoration (B1), Matching as the loading state of Matches with the route drawing itself (B2), Skills chips and tray
   (B3), Matches rows that expand in place (B4), Career family save, hero, entrance and feedback (B5), the About years
   odometer (B6), Welcome's six routes (B7), the Profile screen with "Update my matches" and the Matches banner after
   the answers change (B8), and these parts of B9: the Saved offline banner, the docs pass, the network change
   (see Decided) and the layout polish for large text. A final review of the whole branch found no critical issues;
   its fixes, and a note for every skill under "Skills to build next", were merged on 4 Nov. **Frozen as 0.4.0 on
   4 Nov** (versionCode 2, PR #4 merged into `ui-polish`, local tag `phase2-ui-freeze`). The phase C items wait until
   after the evaluation, so every participant sees the same build.
   **Device checks run on my Galaxy SM-A566B (Android 17) since 4 Nov**, not the emulator: the APK is
   installed over my installed app with `adb install -r` (data kept), and settings changed
   for a check are put back. First phone check (4 Nov, 0.4.0 candidate, dark mode, font 0.9):
   - frame timing (`gfxinfo`): picking skills 465 frames, 4.5% janky, p50 7 ms / p90 11 ms / p99 18 ms (73% janky on
     the emulator); "Find my matches" loading state and reveal 452 frames, 0.9% janky, 5 / 11 / 17 ms; scrolling
     Matches 153 frames, 1.3% janky, 7 / 9 ms. The phone is smooth;
   - passed: a live match against Azure, Saved (score line, timeline sentences, skill counts), Career family (bottom
     bar stays off, Save and its snackbars, Skills to build next notes, the feedback flow), Profile (card line in dark,
     disabled Update with its reason), 200% text (Explore this route wraps in a taller button);
   - two findings, both fixed and checked on the phone on 4 Nov (merged into `study-ui`): at 200% the Matches top card
     broke "Data" / "& AI", and on Career family the status icons drew over Back and Save when scrolled about 160 px.
   Checked on 5 Nov on the 0.5.0 build: I walked the TalkBack and haptics checklist (`L3`, all 25 steps right);
   over a USB cable, Saved offline (banner, disabled update), the Matches error state at 200% (offline copy, both
   buttons on screen) and a match tapped 4 s after airplane mode went off (results about 8 s later, no error) passed.
   Not checked on the phone: the first match after a fresh install (it would wipe my data) and the online
   "couldn't reach its server" copy (checked on the emulator in October).

   The snackbar check on Android 9/10 is a separate item and does not run on the phone, which has Android 17:
   it needs an API 28/29 emulator image, a download of about 1 GB.
   **Next: the 0.5.0 participant build** (branch `study-ui`): Profile, Saved and the layout fixes, reviewed and merged, versionCode 3 and versionName 0.5.0,
   my checklist walk, then the participant build with the study key on 7 Nov.
3. **ML results** – ~~reproduce with `ml/train.py`~~ done 13 Oct on the official files, now with the 2025, 2024 and
   2023 surveys (ML_PIPELINE §4d–4e: 2025 test rows 72.6% acc, 0.499 macro F1, 93.7% top-3 vs 68.9%; 2024 test rows
   78.3%, 0.615, 97.4% vs 72.1%). Still to do: mirror the steps in a Colab notebook in
   `SemProject_MLEngine` for Deliverable 2 and confirm the same numbers (same three file SHA-256, seed 42).
4. **Serve the model** – ~~rewrite `serve.py` for the new bundle~~ done (API v2, ML_PIPELINE §7; `ml/tests/test_api.py` checks
   the labels against `careers.json`), and ~~host it~~ live on Azure App Service (13 Oct, `ml/README.md` "Azure deploy").
   A live match from my phone worked on 4 Nov; the study sync with `P00` is still to test (see "Where we
   are").
5. **Phase 2 evaluation kit:** questionnaire (Likert + open questions, include "Is this career available in Kenya?
   yes/no/not sure" and a free-text box), consent form, ethics paperwork. The feedback export from Room is replaced by
   study sync: participants' runs and answers go to PostgreSQL under their code (`STUDY.md`, "Running a study session").
   The data-handling and ethics note must also mention the warm-up: while a student fills in About you
   and Skills, and on Welcome and Profile, the app calls the Azure API's `GET /health` in the background (at most
   every 3 minutes, only when online). It sends nothing about the student, but the phone does contact the server
   before the student asks for matches.
6. **Deliverable 3 deck:** model comparison table (ML_PIPELINE §4g, `train.py --compare`: LR, RF, HGB, inverse vs sqrt
   weights on both test sets; undersampling is only in §4c), top-3 headline, experience-band limitation, offline functional test (screenshots table), evaluation results.

## Open decisions
- **Research question, gap and problem statement still say "offline" (raised 13 Oct 2026).** The model now runs on
  Azure, so new matches need a connection; only earlier results, saved families and run history open offline (`FEATURES.md`). PROJECT_CONTEXT §2–4 still say prior systems "each needs a connection", that the model is delivered "on a
  phone that works offline" or "through an offline Android app", that the study develops "an offline Android
  application", and that the gap includes "no reviewed system reports offline mobile delivery". Revise the research
  question, the gap sentence and the problem statement to match, or defend the wording, before Deliverable 3; Phase 2
  judgements will also be made on an app that needs a connection.
- Question 13 vs 14 (when the idea was revealed in the interview) – make consistent.
- Mixed-methods label vs Likert-only Phase 2 (see PROJECT_CONTEXT §4).
- Add optional free-text "Tell us more" to the feedback flow (supports the qualitative phase).
- Citation style APA vs IEEE.

## Decided
- 13 Oct 2026 – **Age dropped** from features (app doesn't ask; demographic). Numbers re-reported without it.
- 13 Oct 2026 – **Official survey file**, not the Kaggle copy, for all model work.
- 13 Oct 2026 – **Family mapping final** (ML_PIPELINE §5): cybersecurity, database administrators, "Developer, AI apps or
  physical AI" and applied scientists excluded, on tested evidence. Usable rows 30,159.
- 13 Oct 2026 – Deployed model = the evaluated HGB + sqrt-weights model (80% split), not refitted on all rows.
- 13 Oct 2026 – **Train on the 2025, 2024 and 2023 surveys with every technology question** (a question a year did not
  ask is missing, not "no"); older years keep weight ×1.0. Gate in ML_PIPELINE §4d: on the 2024 test rows macro F1
  +0.059 over the 2025-only model, on the 2025 test rows accuracy −0.40 pt. Widens non-negotiable 1; approved with the
  accuracy plan. 2021–22 tested and not adopted.
- 13 Oct 2026 – **Extra skill columns:** tools (game engines, Docker) and libraries go in, because 2023–24 asked them
  and the all-questions model gains most there (Game/Graphics F1 0.32 to 0.52 on 2024 rows). Operating systems and
  "which describes you" stay out (ML_PIPELINE §4f). The app asks for every option the model knows (`ml/export_catalog.py`).
- 13 Oct 2026 – **Shipped artefact** `ml/models/pathfinder_model.joblib`, version `2026-10-13-hgb-sqrt-2023-25-allq`,
  committed (1.8 MB). Report both test sets, 2025 and 2024, each with its own majority baseline (ML_PIPELINE §4e).
- 13 Oct 2026 – **2026 survey is never trained on.** Its raw data is not in the archive yet (index entry `data` is null
  on 13 Oct), so the planned external later-year test is skipped for now. Re-check the archive before 6 Nov.
- 11 Nov 2026 - **Candidate models may train on the 2026 survey**. 20% of its usable rows are held
  out as a third test set and the 2025 and 2024 test rows do not move. The semester's shipped model, the study app,
  the live API and the numbers in the deliverables stay on 2023 to 2025. Replaces the 13 Oct entry above for candidate
  models only. The shipped model's 2026 forward test (11 Nov, before any training on 2026) is in ML_PIPELINE section 4e.
- 13 Oct 2026 – **The model runs remotely, on Azure App Service B1** (Linux, South Africa North, about $17.74 a month
  from the student credit, budget alert at $20): https://pathfinder-api-ke.azurewebsites.net/. The app calls it by
  default and the demo recommender is removed, so new matches need a connection and earlier results open offline.
- 13 Oct 2026 – **Study data goes to Azure Database for PostgreSQL Flexible Server B1ms** (same resource group, written
  by `POST /study/sync` for participants only). The free B1ms offer should cover it; confirm in Cost analysis.
- 13 Oct 2026 – **Study codes are `P00` to `P99`** (`P00` is the test code, `P01` to `P30` the planned participants),
  because `participant_code` is a `VARCHAR(3)` column on the live database. More than 99 participants would need a
  schema change.
- 13 Oct 2026 - **Matching becomes the loading state of Matches**. "Find my matches" and "Update my matches" open Matches directly, which shows the step header, the three honest
  steps (request built, model answered, run saved; each held at least 400 ms only when it was faster) and a skeleton
  with the result's shape, then draws the route. Cancel or back while loading shows the earlier results with "Update
  cancelled. These are your earlier matches.", or returns to Skills on a first run. The separate Matching screen is
  removed. Built.
- 13 Oct 2026 - **Welcome draws six equal routes**. One line from "You" to each
  career family, none emphasised, because nothing is known about the user yet; Data & AI is no longer the thick line.
  The labels are real text in a column, so lines bend to each label's centre and never overlap text at 200%. Built.
- 13 Oct 2026 - **The first match warms the API up and retries once**. A first match
  after a fresh install failed in a dry run. Measured, the server was not cold (first matches took 1.8 to 2.4 s); the
  failure was the emulator's DNS coming back 20 to 32 s after a network change. Screens that lead to a match (Welcome,
  About, Skills, Profile) now call `GET /health` in the background (at most every 3 minutes, never offline, nothing
  about the student), so the match reuses an open connection (the first `/recommend` then took 0.25 to 0.39 s). A model
  call that fails on a connection error, a timeout or a 5xx is tried once more after 2 s; a 4xx fails at once.
  Timeouts are unchanged, so the worst case is about 62 s before the error, with Cancel working throughout. The error
  copy is chosen by connectivity when the run fails: offline it asks for a connection, online it says PathFinder
  could not reach its server, so it never blames the student's internet when the phone is online. No server change.
  Built.
- 4 Nov 2026 - **Welcome opens on every start**. Returning users no longer skip it: their button
  reads "See my matches" and opens their earlier results (offline too), and the "Takes about a minute" note is hidden.
  New users see Welcome as before.

## Future work (for the report)
- Weight/re-rank recommendations by Kenyan labour-market demand (KLMIS, scraped job ads) – Godwin's request.
- Collect a Kenyan dataset with the same survey questions; retrain and compare global vs local.
- ~~Merge 2023–2025 surveys to strengthen rare families~~ – done 13 Oct (ML_PIPELINE §4d–4e). Left: the 2021–22 surveys
  did not help (§4d); the 2026 survey as an external test once its data is published.
- Try `LanguageWantToWorkWith` as an aspiration signal for students.

## Other artefacts from earlier work (outside this repo)
- HTML design prototype with Drafts 1–3 ("PathFinder – App UI/UX").
- Figma file "PathFinder – Draft 3 (Route map)": https://www.figma.com/design/vAmBfvsOAlK976rxNQWSvQ
  (pre-polish snapshot of Draft 3).
- Earlier Figma files "PathFinder – App Designs" (teal v1) and "PathFinder v2" (tokens/components only).
- Research Methodology deliverables: slides, one-page problem brief (Word), synthesis matrix (Word).
