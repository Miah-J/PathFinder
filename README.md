# PathFinder (Draft 3) – Android project

> Working with Claude Code? Start it in this folder – it reads `CLAUDE.md` automatically. Full context is in `docs/`, the model code in `ml/`.

Kotlin, XML views, Navigation, RecyclerView, Room, Retrofit. Min SDK 24, target SDK 35.

## Open it

1. Unzip the folder.
2. In Android Studio choose **File › Open** and pick the `PathFinder` folder (the one containing `settings.gradle.kts`).
3. Let Gradle sync. If Android Studio offers to upgrade the Android Gradle Plugin, you can accept.
4. Pick an emulator (Pixel, API 34 or newer) and press **Run**.

The app asks the PathFinder API on Azure for matches, so new matches need an internet connection (results from earlier
runs open offline). To use a server on your own computer instead, see "Connect the app to the API" below.

## Screens (Draft 3 "route map")

| Screen | File | Notes |
|---|---|---|
| Welcome | `WelcomeFragment` + `RouteMapView` | Six equal routes from "You", one to each career family, draw in once. Opens on every start; someone with an earlier run gets "See my matches" instead of "Build my profile". |
| About you | `AboutFragment` | Education radio list, years of coding with minus and plus buttons and quick picks. Continue locked until both education and years are chosen. |
| Skills | `SkillsFragment` | 4 category tabs, search across all, removable picks tray, needs 3+ skills. |
| Matches | `MatchesFragment` + `MatchesAdapter` | Matching is its loading state: 3-step progress over a skeleton route, then the route draws itself. Closest match card, other families expand in place. Error state with retry / open earlier results. |
| Career family | `FamilyFragment` | Roles, matched skills, skills to build, save, feedback, share summary. |
| Saved | `SavedFragment` | Saved families + run history from Room. Offline banner, empty state. |
| Profile | `ProfileFragment` | The answers behind the matches, each with a Change button, and "Update my matches". The study card is here in participant builds. |

## Connect the app to the API

By default the app calls the model API on Azure, `https://pathfinder-api-ke.azurewebsites.net/` (App Service in South
Africa North; hosting, deploys and costs are in `ml/README.md`, "Azure deploy"). There is nothing to set up.

To develop against a server on your own computer:

1. Run the FastAPI server from `ml/` (`uvicorn serve:app --host 0.0.0.0 --port 8000`, see `ml/README.md`).
2. Add `pathfinder.apiBaseUrl=http://10.0.2.2:8000/` to `local.properties` (gitignored) and rebuild. `10.0.2.2` is your
   computer as the Android emulator sees it. For a real phone use your laptop's Wi-Fi IP, and add that address to
   `res/xml/network_security_config.xml` (plain http is only allowed to `10.0.2.2` and `localhost`).
3. Delete the line to go back to the Azure API.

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
{ "model_version": "2026-10-13-hgb-sqrt-2023-25-allq",
  "recommendations": [ { "career": "Data/AI", "match_score": 64.2, "reasons": ["Python", "SQL"] } ],
  "ignored": [] }
```

The full contract, with every limit, is in `docs/ML_PIPELINE.md` §7.

`career` must match a `label` in `app/src/main/assets/careers.json`
(`Data/AI`, `Web Developer`, `DevOps/Cloud`, `Systems/Embedded`, `Mobile Developer`, `Game/Graphics`).
If your grouping uses different label strings, change them in `careers.json` – no code changes needed.

## Evaluation data (Phase 2)

Every "Does this match feel right?" answer is stored in the Room table `feedback`
(family, fits yes/no, reason, time, run id). Open **App Inspection › Database Inspector**
in Android Studio while the app runs to view or export it.

Students taking part enter a study code (P00 to P99) on the Profile screen. Runs and answers they create after that are
sent in the background (WorkManager, once the phone is online) to the API's `POST /study/sync`; nothing created before
joining, and nothing from anyone without a code, ever leaves the phone. Contract: `docs/ML_PIPELINE.md` §7 ("Study sync").

**Participant builds need the study key.** Add it to `local.properties` (gitignored; never commit it or paste it
anywhere else) before building the APK you hand out:

```properties
pathfinder.studyKey=<the server's STUDY_API_KEY>
```

Without it the build has no study card on Profile and never syncs. The key lives in the Azure web app's settings. Write
it straight into `local.properties` without showing it (Git Bash; needs `az login` first):

```bash
printf '\npathfinder.studyKey=%s\n' "$(az webapp config appsettings list -g pathfinder-rg -n pathfinder-api-ke --query "[?name=='STUDY_API_KEY'].value" -o tsv)" >> local.properties
```

Run it once; if `local.properties` already has a `pathfinder.studyKey` line, remove the old line first. To try study
sync against a local server instead, run the API with `STUDY_API_KEY=local-test-key` (see `ml/README.md`) and set
`pathfinder.apiBaseUrl` and `pathfinder.studyKey=local-test-key`; remove both lines again when you are done.

**How far the key protects.** It is compiled into the participant APK, so anyone who has the file can read it and write
rows under any code from `P00` to `P99`; it only keeps out people who never had the APK.
- Don't share the participant APK beyond the sessions.
- Rotate the key after the pilot and again after the study: change `STUDY_API_KEY` in the Azure web app settings (the
  site restarts, so not during a session), then rebuild the APK with the new value. An APK with the old key gets HTTP 401
  and stops syncing.
- When cleaning the data, compare each row's `received_at` with the session times and set aside rows from outside them.

### Running a study session

Before the session, build the participant APK with the key in `local.properties` (above) and keep one code per
participant: `P01` to `P30`. `P00` is the test code.

**Check the APK you will hand out.** Install that exact APK on a team phone, join with `P00`, build a profile, open a
family and answer "Does this match feel right?". Then check that the rows arrived: open the database to your own IP (see
step 5) and run the "who has synced" query from `ml/README.md`, "Study sync". A wrong or missing key gives HTTP 401,
which the phone retries quietly for hours, so without this check it would go unnoticed during the session. Then delete
the test rows, one statement per table (a delete is permanent, so read the code in each `WHERE` first):

```sql
DELETE FROM study_feedback WHERE participant_code = 'P00';
DELETE FROM study_runs WHERE participant_code = 'P00';
```

1. The participant joins first: **Profile, Enter study code**, type the code, **Join study**. Runs and answers created
   before joining are never shared, so a returning user must join before they update their profile.
2. Then they build their profile (or, on **Profile**, choose **Update my matches**), see their matches, open the families and answer
   "Does this match feel right?". Each run and answer is saved on the phone and sent in the background.
3. With no connection the answers wait on the phone and sync as soon as it is back online. If connected attempts keep
   failing (a server outage, or a Wi-Fi sign-in page), WorkManager waits longer before each retry, up to 5 hours.
   Reopening the app does not shorten that wait (step 4 does), so keep the phone online.
4. Before the participant leaves, check that their rows arrived: with the phone online, give it a minute, then look for
   their code in the "who has synced" query, and for their answers in the feedback query (`ml/README.md`, "Study sync").
   On the phone, Profile's study card also says it: "Everything is sent to the PathFinder team" once nothing is waiting,
   or for example "1 answer waiting to send". The database stays the final check. If rows are missing, on the phone tap **Stop
   sharing**, then **Enter study code** and join again with the same code. Stopping cancels the waiting retry, and joining
   queues a new sync with no wait. The runs and answers made under that code stay on the phone until they are accepted,
   so they go out then. Only rows made while joined are ever sent (step 1).
5. Afterwards the team checks the rows in the Azure PostgreSQL database. It only accepts connections from Azure, so open
   it to your own IP for the check and close it again (steps and queries: `ml/README.md`, "Azure deploy", "Read the
   study data", and "Study sync"). Delete any `P00` rows left over with the statements above once you have looked at
   them. To analyse the answers, see "Analysing the feedback" in `ml/README.md`: a student who stopped sharing right
   after changing an answer can leave the earlier one on the server.

## Where things live

- Design tokens: `res/values/colors.xml`, `styles.xml`, `themes.xml`
- Fonts: Space Grotesk (headings), DM Sans (body) in `res/font`
- Career descriptions and skills: `assets/careers.json`
- Survey option names: `assets/skill_catalog.json`, generated from the model by `ml/export_catalog.py` and read by
  `data/SkillCatalog.kt`
