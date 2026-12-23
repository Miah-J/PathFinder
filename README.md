# PathFinder

[![Android](https://github.com/Miah-J/PathFinder/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Miah-J/PathFinder/actions/workflows/android.yml)

PathFinder is an Android app that looks at what you have actually worked with (languages, databases, tools,
frameworks), how long you have been coding and how far you are in your education, and tells you which families of
technology careers your skills most resemble. It then shows you why, and which skills would bring you closer.

I built it as a third-year Computer Science student at Strathmore University in Nairobi, for computing students choosing
a specialisation and for the Careers Office that advises them.

<p>
  <img src="docs/readme/welcome.png" width="200" alt="Welcome screen with six coloured routes leading from You to each career family">
  <img src="docs/readme/matches.png" width="200" alt="Matches screen with Data and AI as the closest match at 44 percent">
  <img src="docs/readme/family.png" width="200" alt="Career family page for Data and AI showing how many points each skill adds">
  <img src="docs/readme/planner.png" width="200" alt="Route planner listing the skills that would add most to Data and AI">
</p>

## Contents

- [Why I built it](#why-i-built-it)
- [Two versions of the app](#two-versions-of-the-app)
- [What it does](#what-it-does)
- [How matching works](#how-matching-works)
- [The models and how good they are](#the-models-and-how-good-they-are)
- [Privacy](#privacy)
- [Building the app](#building-the-app)
- [Testing](#testing)
- [Speed](#speed)
- [The ML side](#the-ml-side)
- [The student study](#the-student-study)
- [Where things live](#where-things-live)
- [Troubleshooting](#troubleshooting)
- [Status and what is next](#status-and-what-is-next)
- [Questions and problems](#questions-and-problems)

## Why I built it

The project started with an interview with Godwin, the Careers Office Administrator at Strathmore. Computing students
often come to the office asking which specialisation to pursue, and the office helps them by talking it through: what do you want
to do, and where are you starting from. There is no questionnaire or assessment behind that conversation. The office
records a student's name, year and course, and has no structured way to relate a student's skills to the roles that
exist in the job market. Students who look for work-based learning guidance late can miss the placements that would
have suited them.

PathFinder is my attempt at a structured starting point for that conversation. It doesn't replace an adviser, and the
app says so: the scores are meant to start a conversation with the Careers Office, not to close one.

## Two versions of the app

The same code builds two versions, as Gradle product flavours.

| | `study` | `play` |
|---|---|---|
| For | The students taking part in my evaluation | Everyone, through Google Play later on |
| Version | 0.5.0 | 0.6.0-dev |
| Where matching happens | On a small API I host | On the phone |
| Internet | Needed for new matches | Never needed; the app doesn't ask for the permission |
| Screens | Welcome, About you, Skills, Matches, Career family, Saved, Profile | The same, plus Interests, the route planner, Compare and a family pager |
| Look | The route map in blue | The route map with a colour, a stop shape and an icon for each family |
| App id | `ke.ac.strathmore.pathfinder` | `ke.ac.strathmore.pathfinder.play` |

The study version stays as it is so that every participant judges the same app. New work goes into the play version. It
has its own id, so both can be installed side by side; its launcher name is "PathFinder dev". It is not on Google Play
yet.

## What it does

The design treats careers as routes on a transit map, with you as the first stop. The screenshots here and at the top
come from the play version's screenshot tests, so they show made-up sample data.

<p>
  <img src="docs/readme/skills.png" width="200" alt="Skills screen with Python, SQL and JavaScript picked and suggestions below the tabs">
  <img src="docs/readme/interests.png" width="200" alt="Interests screen asking what you want to work with next">
  <img src="docs/readme/compare.png" width="200" alt="Compare screen with one route to Data and AI and one to Web development">
  <img src="docs/readme/matches-dark.png" width="200" alt="Matches screen in dark mode">
</p>

- **Welcome** draws six equal routes from "You", one to each family, because nothing is known about you yet. A
  returning user sees "See my matches" instead of "Build my profile".
- **About you** asks for your education and years of coding. Zero years is a fine answer.
- **Skills** has four tabs (languages, databases, tools, frameworks) with 255 options between them, and a search that
  understands short names such as "js", "postgres" or "k8s". You need at least three picks. In the play version a small
  live route shows how the six families move with each pick, and it suggests skills often used with yours.
- **Interests** (play) asks what you want to work with next. It is optional. Your answers help tell apart families that
  use the same tools.
- **Matches** draws the route: your closest family in a card, the other five as stops you can open in place. The play
  version puts a word such as "Partial" or "Strong" beside each score.
- **Career family** has the roles, why it fits you, skills to build next, a "Does this match feel right?" question and
  a plain-text summary you can share with an adviser. In the play version you swipe between the six families, and each
  of your skills shows how many points it adds or takes away.
- **Route planner** (play) lists the skills that would bring a family closest, in order, with the points each one adds
  and how many of that family's developers use it. Mark one as "Learning" or "Done"; "Done" adds it to your answers.
- **Compare** (play) puts two families side by side: the skills that help both, the ones that help only one, and what
  would add most to each.
- **Saved** keeps the families you saved and a timeline of how your matches moved between runs. It works offline.
- **Profile** lists the answers behind your matches, lets you change any of them, and offers "Update my matches" once
  they differ from your last run.

The app follows the system dark mode, works at 200% text size, labels its controls for TalkBack and shows each screen's
final state at once when "Remove animations" is on. Every colour, size, motion and line of copy is specified in
[docs/DESIGN_SPEC.md](docs/DESIGN_SPEC.md).

## How matching works

You pick skills from the same option lists the Stack Overflow Developer Survey uses. The app turns your answers into the
same columns the model was trained on, and the model returns a score for each of six career families:

- Web development
- Data and AI
- DevOps and cloud
- Systems and embedded
- Mobile development
- Game and graphics

A score says how closely your skills resemble those of working developers in that family. It is not a probability that
you will succeed there, and the app explains this on a "What does this score mean?" sheet.

```mermaid
flowchart LR
    S["Stack Overflow surveys"] --> T["ml/train.py"]
    T --> A["ml/serve.py, the hosted API"]
    T --> X["ml/export_model.py"]
    X --> F["model.pfm and model_wants.pfm, inside the app"]
    A -->|HTTPS| ST["study version"]
    F -->|on the phone| PL["play version"]
    ST --> R["Room database on the phone"]
    PL --> R
```

The play version carries two models as small binary files, about 1 MB each. One is used when you skip Interests, the other
when you answer it, because a skipped question is not the same as "I want none of these". A plain Kotlin engine
([data/engine](app/src/main/java/ke/ac/strathmore/pathfinder/data/engine)) reads them and gives the same probabilities as
scikit-learn; tests compare the two on saved profiles. Having the model on the phone is also what makes the planner,
Compare and the points on each skill possible: the app adds or removes a skill and scores you again, in under a
millisecond.

Runs, saved families, plans and feedback are kept on the phone in a Room database, so earlier results always open
offline.

## The models and how good they are

All the models are scikit-learn `HistGradientBoostingClassifier`s trained on the official Stack Overflow Developer
Surveys. Only respondents whose role falls in one of the six families count. A question a year did not ask is treated as
missing, not as "no". Age, gender and country are not used. Every result below is on rows held out from training.

Top-3 is the number I lead with, because the app shows a ranked list rather than a single answer. The last column is
what you would score by always answering "Web development", since most developers in the survey are web developers.

**Study version.** Trained on 120,450 respondents from 2023, 2024 and 2025, with square-root class weights so the smaller
families get found more often.

| Test set | Rows | Top-3 accuracy | Accuracy | Macro F1 | Always Web development |
|---|---|---|---|---|---|
| 2025 respondents | 6,032 | 93.7% | 72.6% | 0.499 | 68.9% |
| 2024 respondents | 8,752 | 97.4% | 78.3% | 0.615 | 72.1% |

**Play version.** Trained on 134,013 respondents from 2023 to 2026, plus a thinned copy of each so that people with few
skills are scored better. This is the model used when Interests is skipped:

| Test set | Rows | Top-3 accuracy | Accuracy | Macro F1 | Always Web development |
|---|---|---|---|---|---|
| 2025 respondents | 6,032 | 94.2% | 74.2% | 0.491 | 68.9% |
| 2024 respondents | 8,752 | 97.6% | 80.1% | 0.619 | 72.1% |
| 2026 respondents | 3,391 | 93.2% | 71.8% | 0.459 | 67.5% |

The model used when Interests is answered is scored only on respondents who answered the matching survey question, so its
numbers are not comparable with the table above: top-3 is 97.4% on 2025 rows, 98.0% on 2024 rows and 96.2% on 2026 rows.

**Where it is weak.** Three things to keep in mind:

- **Beginners.** On the 2025 test rows, people with 0 to 2 years of coding are matched correctly 59.0% of the time by the
  study model and 60.7% by the play model, against a 53.8% baseline, on only 117 rows. Most students sit in that band.
  The models learned from working developers, so for beginners the suggestions are a rough guide, and I report it that
  way.
- **Small families.** Game and graphics is the hardest to recognise (F1 of 0.27 on 2025 rows for the study model and 0.23
  for the play model).
- **Kenya.** Only 20 Kenyan respondents landed in the 2025 test set, far too few to say anything about Kenya. That is why
  the second phase of the project asks Strathmore students to judge their own recommendations.

The full story, including the public datasets I tried and rejected, every experiment and the robustness checks, is in
[docs/ML_PIPELINE.md](docs/ML_PIPELINE.md). [docs/MODEL_CARD.md](docs/MODEL_CARD.md) has every number for the play
models, and [ml/experiments/LOG.md](ml/experiments/LOG.md) records each time a test set was looked at.

## Privacy

- **Play version:** your answers are matched on the phone and the app has no internet permission, so it cannot send them
  anywhere. The planner's "Guide" links open in your browser, after telling you so.
- **Study version:** your answers go to my API over HTTPS to work out the matches. The server doesn't store or log them.
  The one exception is a study participant who enters a study code; see [The student study](#the-student-study).
- **Both:** no account, no ads and no analytics. If Android's own backup is on, the app's database (runs, saved families
  and feedback) is part of your phone's backup. A study code is never backed up.

## Building the app

You need Android Studio (or just the command line), the Android SDK for API 37 and a JDK between 17 and 21. The project
uses Kotlin 2.5.0, the Android Gradle Plugin 9.5.3 and Gradle 9.9.4 (the wrapper is included). It compiles for SDK 37,
targets SDK 36, and runs on Android 7.0 (SDK 24) and later. It is written with XML views, ViewBinding, the Navigation component,
Room, Retrofit, WorkManager and coroutines, which match the labs of my mobile development unit, so there is no Compose.

```bash
git clone https://github.com/Miah-J/PathFinder.git
cd PathFinder
./gradlew installPlayDebug     # the play version, on a connected phone or emulator
./gradlew installStudyDebug    # the study version
```

On Windows without a Unix shell, use `gradlew.bat`. There is nothing to configure: no key or account is needed for either
version.

In Android Studio, open this folder with **File > Open** (the one with `settings.gradle.kts`), let Gradle sync, choose
`playDebug` or `studyDebug` under **Build Variants**, pick a phone or an emulator with API 34 or newer, and press
**Run**.

| Command | What it builds |
|---|---|
| `./gradlew assembleDebug` | Debug APKs of both versions, in `app/build/outputs/apk/` |
| `./gradlew assemblePlayRelease` | The play version shrunk with R8, unsigned |
| `./gradlew assemblePlayBenchmark` | The same, signed with the debug key so it installs, for the speed tests |

`local.properties` holds settings for your computer only and is never committed. Two optional lines matter to this
project, `pathfinder.apiBaseUrl` (next section) and `pathfinder.studyKey` ([The study key](#the-study-key)).

### Using a local API (study version)

Only the study version talks to a server. By default it calls the API at
`https://pathfinder-xwsf.onrender.com/`, so there is nothing to set up. To work against a server on your own computer:

1. Start the server from `ml/` with `uvicorn serve:app --host 0.0.0.0 --port 8000` (setup in
   [ml/README.md](ml/README.md)).
2. Add `pathfinder.apiBaseUrl=http://10.0.2.2:8000/` to `local.properties` (it is gitignored) and rebuild. `10.0.2.2`
   is your computer as the emulator sees it. For a real phone, use your laptop's Wi-Fi address and add it to
   `res/xml/network_security_config.xml`, which only allows plain http to `10.0.2.2` and `localhost`.
3. Delete the line to go back to the hosted API.

The app sends a request like this to `POST /recommend`:

```json
{
  "answers": {
    "LanguageHaveWorkedWith": ["Python", "SQL"],
    "DatabaseHaveWorkedWith": ["PostgreSQL"],
    "PlatformHaveWorkedWith": [],
    "WebframeHaveWorkedWith": ["Django"],
    "EdLevel": ["Some college/university study without earning a degree"]
  },
  "years_code": 1
}
```

and gets back every family, highest first:

```json
{ "model_version": "2026-10-13-hgb-sqrt-2023-25-allq",
  "recommendations": [ { "career": "Data/AI", "match_score": 64.2, "reasons": ["Python", "SQL"] } ],
  "ignored": [] }
```

Each `career` must equal a `label` in `app/src/main/assets/careers.json` (`Data/AI`, `Web Developer`, `DevOps/Cloud`,
`Systems/Embedded`, `Mobile Developer`, `Game/Graphics`). The option strings are the survey's exact wording; the app
reads them from `assets/skill_catalog.json`, which `ml/export_catalog.py` generates from the model, so nobody retypes
them. The full contract and its limits are in [docs/ML_PIPELINE.md](docs/ML_PIPELINE.md), section 7.

## Testing

| What | Command | Needs |
|---|---|---|
| Unit and screenshot tests | `./gradlew testPlayDebugUnitTest testStudyDebugUnitTest` | Nothing |
| Static analysis | `./gradlew detekt lintPlayDebug lintStudyDebug` | Nothing |
| Whole flows on a device | `./gradlew connectedPlayDebugAndroidTest connectedStudyDebugAndroidTest` | A phone or emulator |
| Model and API | `python -m pytest`, from `ml/` | Python 3.12 |

- **Screenshot tests** draw the screens in light and dark at 100% and 200% text and compare them with the images in
  `app/src/test/snapshots`. A changed colour or layout fails the build and leaves a `*_compare.png` in
  `app/build/outputs/roborazzi`. If the change is intended, record new images with
  `./gradlew recordRoborazziStudyDebug recordRoborazziPlayDebug` and look at them before committing.
- **Flow tests** walk the app the way a person does: first run, cancelled and failed matches, saving and undoing,
  feedback, the planner, Interests and Compare. They also check that data from older versions survives an upgrade.
- **Device tests clear the app's data.** Use an emulator, or a phone whose PathFinder data you don't need. Keep the
  screen on and unlocked while they run.
- lint and detekt fail on anything new. Older findings are listed in `app/lint-baseline.xml` and
  `config/detekt-baseline.xml`.

GitHub Actions runs all four on every pull request ([android.yml](.github/workflows/android.yml)); the model tests run
when `ml/` changes.

## Speed

Measured on 22 December 2026 on my own phone (Galaxy SM-A566B, Android 17, 120 Hz), play version, release settings:

| | Median | Budget |
|---|---|---|
| Cold start to first frame | 400 ms | 1,000 ms |
| One match, all six families with reasons | 0.7 ms | 1 ms |
| Rescoring on each skill you pick | 0.2 ms | 8 ms |
| A five-step plan | 4.8 ms | 100 ms |

The one moment that still misses a 16 ms frame is the first draw of the results, at 44 to 57 ms. All the numbers, how
they were taken and how to repeat them are in [docs/QUALITY.md](docs/QUALITY.md).

## The ML side

Everything in `ml/` is Python 3.12 with pandas, scikit-learn 1.9.1 (pinned), joblib and FastAPI.

```bash
cd ml
python -m venv .venv
source .venv/bin/activate      # Windows: .venv\Scripts\activate
pip install -r requirements.txt
python -m pytest
uvicorn serve:app --port 8000  # then open http://localhost:8000/docs
```

| File | What it does |
|---|---|
| `train.py` | Builds a model from the survey files |
| `features.py` | Turns survey answers, or an app request, into model columns |
| `evaluate.py` | Scores a model, or compares two on the same rows |
| `check_model.py` | Re-scores the saved model and runs the robustness checks |
| `calibrate.py` | Makes scores mean what they say, and freezes a model |
| `export_model.py` | Writes the files the play version carries |
| `export_catalog.py` | Writes the app's skill lists from the model |
| `serve.py`, `study_api.py` | The API and the study sync |

Three trained models are committed: `models/pathfinder_model.joblib` serves the API, and the two in `models/candidates`
are the ones exported to the play version. The survey files are too large to commit; [ml/README.md](ml/README.md)
explains how to download them, check their hashes and reproduce the numbers above. Only load a `.joblib` file you trust,
because loading one can run code.

### Hosting and deploys

The API and the study database run on Render, at https://pathfinder-xwsf.onrender.com/. Render's free tier puts
the service to sleep when it is idle, so the first request after a quiet spell takes about 40 seconds while it wakes.

I first deployed the API on Azure App Service (B1, Linux, South Africa North) with the study database on Azure Database
for PostgreSQL, and moved both to Render when my Azure student credits ran out. The Azure copy of the API is still up as
a backup, at `https://pathfinder-api-ke.azurewebsites.net/`. A push to `main` that changes the server's files in `ml/`
still deploys it through `.github/workflows/deploy-api.yml`, which signs in to Azure with OpenID Connect and keeps no
password. The first automatic deploy succeeded on 5 November 2026, after I added a second federated credential for the
ID-based subject that GitHub now puts in its tokens. Resource names, manual deploys and costs are in
[ml/README.md](ml/README.md), "Azure deploy". Avoid pushing `ml/` changes to `main` during a study session: a deploy
restarts the site and new matches fail for a minute or two.

## The student study

<p>
  <img src="docs/readme/study-matches.png" width="200" alt="Study version, Matches with Data and AI as the closest match at 36 percent">
  <img src="docs/readme/study-career-family.png" width="200" alt="Study version, Career family page for Data and AI with its common roles">
  <img src="docs/readme/study-saved.png" width="200" alt="Study version, Saved with one saved family and the timeline of runs">
</p>

The second phase of the project asks 20 to 30 Strathmore computing students whether their recommendations feel right.
Only participants share anything. A participant enters a study code (`P01` to `P30`; `P00` is the test code) on the
Profile screen, and from then on their runs and "Does this match feel right?" answers are sent in the background to
the API's `POST /study/sync` and stored under that code. Nothing made before joining, and nothing from anyone without a
code, leaves the phone. Names and contact details are never sent. The contract is in
[docs/ML_PIPELINE.md](docs/ML_PIPELINE.md), section 7, "Study sync". On a phone outside the study, every answer stays
in the Room table `feedback`, which you can read with Android Studio's Database Inspector.

### The study key

Only a study build made with the study key shows the study card on Profile. The key is the `STUDY_API_KEY` environment
variable of the Render web service (Render dashboard, the service's Environment tab). Copy it into `local.properties`
as `pathfinder.studyKey=<key>`. The command below reads the old key from the Azure backup instead (Git Bash, after
`az login`):

```bash
printf '\npathfinder.studyKey=%s\n' "$(az webapp config appsettings list -g pathfinder-rg -n pathfinder-api-ke --query "[?name=='STUDY_API_KEY'].value" -o tsv)" >> local.properties
```

Remove any older `pathfinder.studyKey` line first. Never commit the key or paste it anywhere else, and take the line
out again once the participant APK is built, so later builds don't carry it by accident. To try the sync against a
local server, run the API with `STUDY_API_KEY=local-test-key` and set both `pathfinder.apiBaseUrl` and
`pathfinder.studyKey=local-test-key`.

Be clear about what the key protects. It is compiled into the participant APK, so anyone who has the file can read it
and write rows under any code. It keeps out people who never had the APK, nothing more. So don't share the APK beyond
the sessions, rotate the key after the pilot and after the study (change the Render setting outside a session, then
rebuild; an APK with the old key gets HTTP 401 and stops syncing), and when cleaning the data, set aside any row whose
`received_at` falls outside the session times.

### Running a study session

Before the session, build the participant APK with the key (`./gradlew assembleStudyDebug`, which writes
`app/build/outputs/apk/study/debug/`) and check it end to end. A wrong key fails quietly: the
phone just keeps retrying, so you would not notice during a session. Install that exact APK on a test phone, join with
`P00`, build a profile, open a family and answer the feedback question. Then open the database to your own IP and look
for the `P00` rows with the "who has synced" query (both are in [ml/README.md](ml/README.md), "Read the study data" and
"Study sync"). Delete the test rows afterwards, one statement per table, reading the code in each `WHERE` before you run
it:

```sql
DELETE FROM study_feedback WHERE participant_code = 'P00';
DELETE FROM study_runs WHERE participant_code = 'P00';
```

With each participant:

1. Join first. On Profile, tap **Enter study code**, type the code and tap **Join study**. Runs and answers made
   before joining are never shared, so a returning user joins before they update anything.
2. Then use the app as normal. Build the profile (or tap **Update my matches** on Profile), look at the matches,
   open families and answer "Does this match feel right?". Each run and answer is saved on the phone and sent in the
   background.
3. Keep the phone online. Answers made offline wait and go out once the phone reconnects. If online attempts keep
   failing, for example during a server outage or behind a Wi-Fi sign-in page, the phone waits longer before each
   retry, up to 5 hours, and reopening the app doesn't shorten that.
4. Check before they leave. Give the phone a minute online. Profile's study card says "Everything is sent to the
   PathFinder team" once nothing is waiting, or something like "1 answer waiting to send". The database is the final
   check: look for their code in the "who has synced" query and their answers in the feedback query. If rows are
   missing, tap **Stop sharing**, then **Enter study code** and join again with the same code. That cancels the waiting
   retry and sends straight away, and the rows made under that code are still on the phone until the server accepts
   them.

After the sessions, read the rows in the Render PostgreSQL database, using the external connection string from the
Render dashboard. Rows from before the move to Render are in the Azure database, which only accepts connections from
Azure, so open its firewall to your own IP for that check and close it again afterwards (commands in
[ml/README.md](ml/README.md)). Delete any leftover `P00` rows with the statements above. Before analysing, read
"Analysing the feedback" in the same file: a student who stopped sharing right after changing an answer can leave the
earlier answer on the server.

## Where things live

```
app/                 the Android app
  src/main/          code, layouts and text shared by both versions
  src/study/         what only the study version has
  src/play/          what only the play version has: models, colours, feature switches
  src/test*/         unit and screenshot tests, with their images in snapshots/
  src/androidTest*/  flow tests and database upgrade tests
  schemas/           every version of the Room database, for the upgrade tests
benchmark/           start-up and frame timing on a phone
microbenchmark/      timing of the on-device engine
ml/                  training, evaluation, export and the API
docs/                design spec, ML write-up, model card, speed, project context and roadmap
tools/               scripts that drive a phone or emulator for checks
config/              detekt rules
```

Inside `app/src/main`:

- `java/.../data` holds Room, the API clients, the on-device engine and the study sync; `java/.../ui` holds the screens,
  motion (`Motion.kt`) and haptics (`Haptics.kt`).
- `assets/careers.json` has the family descriptions, roles and skills; `assets/skill_catalog.json` has the survey option
  names.
- `res/values` and `res/values-night` hold the colour, type and theme tokens. The fonts are Space Grotesk and DM Sans.
- Features that only the play version shows are switches in `res/values/bools.xml`, off here and on in `src/play`.

## Troubleshooting

- **The build fails before it starts, or mentions a Java version.** I build and test with Java 21, and Android Studio's
  bundled runtime is Java 25. Point `JAVA_HOME` at a JDK 17 to 21, for example Eclipse Adoptium 21. Android Studio
  itself has to be Rabbit 2 (2026.2.2) or newer to open the project.
- **The first match in the study version takes most of a minute, or fails.** The free server sleeps when idle and needs
  about 40 seconds to wake. Try again.
- **A screenshot test fails on a change you didn't mean to make.** Open the `*_compare.png` in
  `app/build/outputs/roborazzi` to see what moved.
- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`.** The phone has a build signed with another computer's debug key. Uninstalling
  it fixes this but deletes the app's data.
- **Device tests hang or time out.** Check that the screen is on and unlocked, and that nothing (a call banner, for
  example) covers the app.

## Status and what is next

The study version is finished. The play version is in progress, and the next steps are a fuller history of your runs, a
share card and a home screen widget, layouts for tablets, Kiswahili, and a privacy page with a way to delete everything,
before it goes to Google Play. The plan and the decisions behind it are in [docs/ROADMAP.md](docs/ROADMAP.md).

## Questions and problems

Open an [issue](https://github.com/Miah-J/PathFinder/issues) and say which version you used (Profile shows it), your phone
and what you expected to happen. Please don't put a study code or key in an issue.

There is no licence file yet, so the code is here to read and learn from, but it isn't licensed for reuse. Ask me first.

## Author

Built by Nehemiah Joel Wanjala: the Android app, the machine learning model and its data pipeline, the API and its
deployment.

PathFinder is my capstone for ICS 3202 Artificial Intelligence and ICS 3102 Mobile Application Development in the BSc
Informatics and Computer Science at Strathmore University. Thanks to Godwin at the Careers Office, who gave time for the
interview and is helping find student evaluators.

## Credits

- Skill data: the Stack Overflow Developer Survey 2023, 2024, 2025 and 2026, under the Open Database License (ODbL).
- In-demand labels: O\*NET 31.0 data from the US Department of Labor (USDOL/ETA) under CC BY 4.0, adapted for
  PathFinder and not endorsed by USDOL/ETA. O\*NET is a trademark of USDOL/ETA.
- Fonts: Space Grotesk and DM Sans, both under the SIL Open Font License (DM Sans's licence text is in `docs/licenses/`).

## A note on AI assistance

I used AI coding tools while building this project. My course treats submitting generative-AI output as your own
work as a serious offence, so I treat everything here as material I have to understand, run and be able to explain
myself. Report text is written in my own words, and I declare my AI use as the course guidance asks.
