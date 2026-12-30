# PathFinder

[![Android](https://github.com/Miah-J/PathFinder/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Miah-J/PathFinder/actions/workflows/android.yml)

PathFinder is an Android app for computing students who are choosing a specialisation. You pick the languages, tools and
frameworks you have used, and it ranks six families of technology careers by how closely your skills resemble those of
working developers. Then it shows why, and which skills would bring you closer.

The model runs on the phone. The Play version has no internet permission, so it can't send your answers anywhere.

<p>
  <a href="docs/demo/pathfinder.mp4"><img src="docs/demo/preview.gif" width="260" alt="Picking skills until the closest family changes from Web to Data and AI, the matches drawing, a planner step marked done, and Journey replaying three runs"></a>
</p>

**[Download PathFinder 1.0.0](https://github.com/Miah-J/PathFinder/releases/latest)** for Android 7.0 or later.

[Watch the full demo](docs/demo/pathfinder.mp4) (68 seconds, no sound). It was recorded on a real phone, with made-up
answers.

<p>
  <img src="docs/readme/skills.png" width="200" alt="Skills screen with Python, SQL and JavaScript picked and suggestions below the tabs">
  <img src="docs/readme/matches.png" width="200" alt="Matches screen with Data and AI as the closest match at 44 percent">
  <img src="docs/readme/family.png" width="200" alt="Career family page for Data and AI showing how many points each skill adds">
  <img src="docs/readme/planner.png" width="200" alt="Route planner listing the skills that would add most to Data and AI">
</p>

Every screen, and the difference between the Play and study versions, is in [docs/FEATURES.md](docs/FEATURES.md).

## Results

- **Python's answers, computed in Kotlin.** I train the model with scikit-learn and wrote a
  [Kotlin engine](app/src/main/java/ke/ac/strathmore/pathfinder/data/engine) that runs its decision trees on the phone.
  On 500 saved profiles for each of the two models, a test checks that every probability is within 1e-12 of
  scikit-learn's.
- **0.7 ms per match.** That is the median on a Galaxy SM-A566B for all six families with reasons. Updating the scores as
  you tap each skill takes 0.2 ms, and a cold start 400 ms. ([how I measured](docs/QUALITY.md))
- **The right family is in the top three 94.2% of the time**, on 6,032 people from the 2025 Stack Overflow survey that
  the model never saw. Always naming the three biggest families would already score 87.4%, so the model cuts the misses
  from 12.6% to 5.8%. This is the model used when the optional Interests step is skipped.
  ([all results](docs/RESULTS.md))

## How it works

```mermaid
flowchart LR
    S["Stack Overflow surveys<br/>134,013 developers"] --> T["Train and calibrate<br/>Python, scikit-learn"]
    T --> F["Two model files<br/>about 1 MB each"]
    F --> K["Kotlin engine<br/>on the phone"]
    K --> M["Matches, planner,<br/>Compare"]
    M --> R["Room database<br/>on the phone"]
```

The app is Kotlin with XML views, Room and coroutines. An earlier version, built for a student study, sends the answers
to a FastAPI service instead ([docs/HOSTING.md](docs/HOSTING.md)).

## Run it

You need the Android SDK for API 37 and a JDK from 17 to 21. No key or account is needed.

```bash
git clone https://github.com/Miah-J/PathFinder.git
cd PathFinder
./gradlew installPlayDebug     # on a connected phone or emulator
```

It runs on Android 7.0 and later. The code has 599 JVM test functions (screenshot tests included), 26 that run on a
device and 263 in Python, and GitHub Actions runs them on pull requests
(the Python ones when `ml/` changes). Commands, the local API, the model training
steps and troubleshooting are in [docs/BUILDING.md](docs/BUILDING.md).

## Limits

- **Beginners.** With 0 to 2 years of coding, the top match is right 60.7% of the time against 53.8% for always
  answering "Web development", and the top three 85.5% against 78.6%. That is on only 117 people. Most students are in
  this group, so for them the matches are a rough guide.
- **Small families.** Game and graphics is the hardest to recognise (F1 of 0.23).
- **Kenya.** Only 20 Kenyan respondents are in the 2025 test set, too few to say how well it works here.
- **What a score means.** It is a resemblance to developers in that field, not a chance of success. It is meant to
  start a conversation with a careers adviser, not to replace one.
- **Not on Google Play yet.** For now you install it from [GitHub Releases](https://github.com/Miah-J/PathFinder/releases).

## More

[Features](docs/FEATURES.md) ·
[Results](docs/RESULTS.md) ·
[Model card](docs/MODEL_CARD.md) ·
[ML write-up](docs/ML_PIPELINE.md) ·
[Building and testing](docs/BUILDING.md) ·
[Speed](docs/QUALITY.md) ·
[Hosting](docs/HOSTING.md) ·
[Student study](docs/STUDY.md) ·
[Design spec](docs/DESIGN_SPEC.md)

Found a problem? Open an [issue](https://github.com/Miah-J/PathFinder/issues) with the version from the Profile screen,
your phone and what you expected.

## Author

Built by Nehemiah Joel Wanjala: the Android app, the machine learning model and its data pipeline, the API and its
deployment. I study Informatics and Computer Science at Strathmore University in Nairobi, and PathFinder began as my
capstone there. Thanks to Godwin at the Careers Office, who gave time for the interview that started it.

## Licence

The code is under the [Apache License 2.0](LICENSE), copyright 2026 Nehemiah Joel Wanjala. The survey data, the O\*NET
labels and the fonts keep their own licences, listed below.

## Credits

- Skill data: the Stack Overflow Developer Survey 2023, 2024, 2025 and 2026, under the Open Database License (ODbL).
- In-demand labels: O\*NET 31.0 data from the US Department of Labor (USDOL/ETA) under CC BY 4.0, adapted for
  PathFinder and not endorsed by USDOL/ETA. O\*NET is a trademark of USDOL/ETA.
- Fonts: Space Grotesk and DM Sans, both under the SIL Open Font License (licence texts in `docs/licenses/`).

## A note on AI assistance

I used AI coding tools while building this project. I treat everything here as material I have to understand, run and be
able to explain myself.
