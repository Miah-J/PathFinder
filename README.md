# PathFinder (Draft 3) – Android project

> Working with Claude Code? Start it in this folder – it reads `CLAUDE.md` automatically. Full context is in `docs/`, the model code in `ml/`.

Kotlin, XML views, Navigation, RecyclerView, Room, Retrofit. Min SDK 24, target SDK 35.

## Open it

1. Unzip the folder.
2. In Android Studio choose **File › Open** and pick the `PathFinder` folder (the one containing `settings.gradle.kts`).
3. Let Gradle sync. If Android Studio offers to upgrade the Android Gradle Plugin, you can accept.
4. Pick an emulator (Pixel, API 34 or newer) and press **Run**.

The app runs straight away with the **demo recommender**, so you can click through every screen without the backend.

## Screens (Draft 3 "route map")

| Screen | File | Notes |
|---|---|---|
| Welcome | `WelcomeFragment` | Routes draw in once (animated vector). Skipped for returning users. |
| About you | `AboutFragment` | Education radio list, years stepper + quick picks. Continue locked until education chosen. |
| Skills | `SkillsFragment` | 4 category tabs, search across all, removable picks tray, needs 3+ skills. |
| Matching | `MatchingFragment` | 3-step progress, skeleton preview, error state with retry / open earlier results. |
| Matches | `MatchesFragment` + `MatchesAdapter` | Route line: closest match card, other families expand in place. |
| Career family | `FamilyFragment` | Roles, matched skills, skills to build, save, feedback, share summary. |
| Saved | `SavedFragment` | Saved families + run history from Room. Offline banner, empty state. |

## Connect the real model

1. Run the FastAPI server from `ml/` (`uvicorn serve:app --host 0.0.0.0 --port 8000`, see `ml/README.md`).
2. In `app/build.gradle.kts` set `USE_DEMO_MODEL` to `false`.
3. Emulator: keep `API_BASE_URL = http://10.0.2.2:8000/`. Real phone: use your laptop's Wi-Fi IP and add it to `res/xml/network_security_config.xml`.

The app sends:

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

and expects:

```json
{ "recommendations": [ { "career": "Data/AI", "match_score": 64.2, "reasons": ["Python", "SQL"] } ] }
```

`career` must match a `label` in `app/src/main/assets/careers.json`
(`Data/AI`, `Web Developer`, `DevOps/Cloud`, `Systems/Embedded`, `Mobile Developer`, `Game/Graphics`).
If your grouping uses different label strings, change them in `careers.json` – no code changes needed.

## Evaluation data (Phase 2)

Every "Does this match feel right?" answer is stored in the Room table `feedback`
(family, fits yes/no, reason, time, run id). Open **App Inspection › Database Inspector**
in Android Studio while the app runs to view or export it.

Students taking part enter a study code (P00 to P99) on the Saved screen. Runs and answers they create after that are
sent in the background (WorkManager, once the phone is online) to the API's `POST /study/sync`; nothing created before
joining, and nothing from anyone without a code, ever leaves the phone. Contract: `docs/ML_PIPELINE.md` §7 ("Study sync").

**Participant builds need the study key.** Add it to `local.properties` (gitignored; never commit it or paste it
anywhere else) before building the APK you hand out:

```properties
pathfinder.studyKey=<the server's STUDY_API_KEY>
```

Without it the build has no study card on Saved and never syncs. To try it locally, run the API with
`STUDY_API_KEY=local-test-key` (see `ml/README.md`) and set `pathfinder.studyKey=local-test-key`; remove the line again
when you are done.

## Where things live

- Design tokens: `res/values/colors.xml`, `styles.xml`, `themes.xml`
- Fonts: Space Grotesk (headings), DM Sans (body) in `res/font`
- Career descriptions and skills: `assets/careers.json`
- Survey option names: `data/SkillCatalog.kt`
