# Building and testing

## Building the app

You need Android Studio (or just the command line), the Android SDK for API 37 and a JDK between 17 and 21. The project
uses Kotlin 2.5.0, the Android Gradle Plugin 9.5.3 and Gradle 9.9.4 (the wrapper is included). It compiles for SDK 37,
targets SDK 36, and runs on Android 7.0 (SDK 24) and later. It is written with XML views, ViewBinding, the Navigation component,
Room, Retrofit, WorkManager and coroutines, which match the labs of my mobile development unit. One screen of the play
version, Journey, is written in Jetpack Compose with Material 3, inside the same Navigation graph; the study version has
no Compose in it.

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
project, `pathfinder.apiBaseUrl` (next section) and `pathfinder.studyKey` ([STUDY.md](STUDY.md), "The study key").

### Using a local API (study version)

Only the study version talks to a server. By default it calls the API at
`https://pathfinder-xwsf.onrender.com/`, so there is nothing to set up. To work against a server on your own computer:

1. Start the server from `ml/` with `uvicorn serve:app --host 0.0.0.0 --port 8000` (setup in
   [ml/README.md](../ml/README.md)).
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
them. The full contract and its limits are in [ML_PIPELINE.md](ML_PIPELINE.md), section 7.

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

GitHub Actions runs all four on every pull request ([android.yml](../.github/workflows/android.yml)); the model tests run
when `ml/` changes.

## Training and serving the model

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
are the ones exported to the play version. The survey files are too large to commit; [ml/README.md](../ml/README.md)
explains how to download them, check their hashes and reproduce the numbers in [RESULTS.md](RESULTS.md). Only load a `.joblib` file you trust,
because loading one can run code.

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
