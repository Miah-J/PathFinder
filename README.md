# PathFinder

PathFinder is an Android app that looks at what you have actually worked with (languages, databases, tools,
frameworks), how long you have been coding and how far you are in your education, and tells you which families of
technology careers your skills most resemble. I built it as a third-year Computer Science student at Strathmore
University in Nairobi, for computing students choosing a specialisation and for the Careers Office that
advises them.

Version 0.5.0 is the build for the student evaluation in November 2026.

<p>
  <img src="docs/readme/welcome.png" width="200" alt="Welcome screen with six routes leading from You to each career family">
  <img src="docs/readme/matches.png" width="200" alt="Matches screen with Data and AI as the closest match at 36 percent">
  <img src="docs/readme/career-family.png" width="200" alt="Career family screen for Data and AI with its common roles">
</p>

## Why I built it

The project started with an interview with Godwin, the Careers Office Administrator at Strathmore. Computing students often come to
the office asking which specialisation to pursue, and the office helps them by talking it through: what do you want
to do, and where are you starting from. There is no questionnaire or assessment behind that conversation. The office
records a student's name, year and course, and has no structured way to relate a student's skills to the roles that
exist in the job market. Students who look for work-based learning guidance late can miss the placements that would
have suited them.

PathFinder is my attempt at a structured starting point for that conversation. It doesn't replace an adviser, and the
app says so: the scores are meant to start a conversation with the Careers Office, not to close one.

## How it works

You pick the skills you have used, even in a class project, from the same option lists the Stack Overflow Developer
Survey uses. You add your education level and your years of coding. The app sends those answers over HTTPS to a small
API on Render, which runs a classifier and returns a score for each of six career families:

- Web development
- Data and AI
- DevOps and cloud
- Systems and embedded
- Mobile development
- Game and graphics

A score says how closely your skills resemble those of working developers in that family. It is not a probability that
you will succeed there, and the app explains this on a "What does this score mean?" sheet. Each family has a page with
common roles, the skills you already have that point there, and skills worth adding next (marked when US job ads list
them as in demand, from O\*NET). Your runs, saved families and feedback are kept on the phone in Room, so earlier
results still open offline. New matches need a connection.

### The model

The classifier is a scikit-learn `HistGradientBoostingClassifier` with square-root class weights. It was trained on the
official Stack Overflow Developer Surveys for 2023, 2024 and 2025: 135,234 respondents whose role falls in one of the
six families, of which 120,450 train the model and the rest are held out for testing. A question a year did not ask is
treated as missing, not as "no". Age, gender and country are not used.

On the held-out rows:

| Test set | Rows | Top-3 accuracy | Accuracy | Macro F1 | Always guessing Web development |
|---|---|---|---|---|---|
| 2025 respondents | 6,032 | 93.7% | 72.6% | 0.499 | 68.9% |
| 2024 respondents | 8,752 | 97.4% | 78.3% | 0.615 | 72.1% |

Top-3 is the number I lead with, because the app shows a ranked list rather than a single answer. Accuracy only sits
a few points above the baseline, because most developers in the survey are web developers and that is hard to beat on
a single guess. The weighting gives up a little accuracy so the smaller families (game, DevOps, data) get found more
often.

The weakest group matters most for this project. On the 2025 test rows, people with 0 to 2 years of coding are matched
correctly 59.0% of the time against a 53.8% baseline, with 87.2% top-3, on only 117 rows. Most students sit in that
band. The model learned from working developers, so for beginners its suggestions are a rough guide, and I report it
that way. Only 20 Kenyan respondents landed in the 2025 test set, far too few to say anything about Kenya, which is why
the second phase of the project asks Strathmore students to judge their own recommendations.

The full story, including the ten datasets I tried and rejected, every experiment and the robustness checks, is in
[docs/ML_PIPELINE.md](docs/ML_PIPELINE.md).

## A tour of the app

<p>
  <img src="docs/readme/skills.png" width="200" alt="Skills screen with Python, SQL and JavaScript picked">
  <img src="docs/readme/saved.png" width="200" alt="Saved screen with a saved family and the run timeline">
  <img src="docs/readme/profile.png" width="200" alt="Profile screen showing the answers behind the matches">
</p>

The design treats careers as routes on a transit map, with you as the first stop.

- **Welcome** draws six equal routes from "You", one to each family, because nothing is known about you yet. A
  returning user sees "See my matches" instead of "Build my profile".
- **About you** asks for your education and years of coding. Zero years is a fine answer.
- **Skills** has four tabs (languages, databases, tools, frameworks) and a search that understands short names such as
  "js", "postgres" or "k8s". You need at least three picks.
- **Matches** shows the steps of the match while it runs, then draws the route: your closest family in a card, the
  other five as stops you can open in place.
- **Career family** has the roles, why it fits you, skills to build next, a "Does this match feel right?" question and
  a plain-text summary you can share with an adviser.
- **Saved** keeps the families you saved and a timeline of how your matches moved between runs. It works offline.
- **Profile** lists the answers behind your matches, lets you change any of them, and offers "Update my matches" once
  they differ from your last run.

The app follows the system dark mode, works at 200% text size, labels every control for TalkBack and shows its final
state at once when "Remove animations" is on. The design rules are in [docs/DESIGN_SPEC.md](docs/DESIGN_SPEC.md).

## Building the app

You need Android Studio (or just the command line) and a JDK between 17 and 21. The project uses Kotlin 2.0.21, Gradle
8.9 (the wrapper is included), compile and target SDK 35 and min SDK 24. It is written with XML views, ViewBinding,
the Navigation component, Room, Retrofit and coroutines, which match the labs of the mobile development unit, so there
is no Compose.

1. Open this folder in Android Studio with **File > Open** (the folder with `settings.gradle.kts`) and let Gradle sync.
2. Pick an emulator, API 34 or newer, or a phone with USB debugging, and press **Run**.

From a terminal:

```bash
./gradlew assembleDebug
./gradlew installDebug
```

Android Studio's bundled runtime is Java 25, which is too new for Gradle 8.9. If a command-line build fails before it
starts, point `JAVA_HOME` at a JDK 17 to 21, for example Eclipse Adoptium 21.

Unit tests and lint run with `./gradlew testDebugUnitTest lintDebug`.

### Using a local API

By default the app calls the API at `https://pathfinder-xwsf.onrender.com/`, so there is nothing to set up. To
work against a server on your own computer:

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

## The ML side

Everything in `ml/` is Python 3.12 with pandas, scikit-learn 1.9.1 (pinned), joblib and FastAPI. `train.py` builds the
model from the three survey files, `check_model.py` re-scores the saved model and runs the robustness checks, and
`serve.py` is the API. The trained model, `ml/models/pathfinder_model.joblib` (1.8 MB), is committed; the survey CSVs
are not, and [ml/README.md](ml/README.md) explains how to download them, check their hashes and reproduce the numbers
above. `python -m pytest` runs the tests.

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

The second phase of the project asks 20 to 30 Strathmore computing students whether their recommendations feel right.
Only participants share anything. A participant enters a study code (`P01` to `P30`; `P00` is the test code) on the
Profile screen, and from then on their runs and "Does this match feel right?" answers are sent in the background to
the API's `POST /study/sync` and stored under that code. Nothing made before joining, and nothing from anyone without a
code, leaves the phone. Names and contact details are never sent. The contract is in
[docs/ML_PIPELINE.md](docs/ML_PIPELINE.md), section 7, "Study sync". On a phone outside the study, every answer stays
in the Room table `feedback`, which you can read with Android Studio's Database Inspector.

### The study key

Only a build made with the study key shows the study card on Profile. The key is the `STUDY_API_KEY` environment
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

Before the session, build the participant APK with the key and check it end to end. A wrong key fails quietly: the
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

- `app/src/main/java/ke/ac/strathmore/pathfinder/data` holds Room, the API clients and the study sync;
  `.../ui` holds the screens, motion (`Motion.kt`) and haptics (`Haptics.kt`).
- `app/src/main/assets/careers.json` has the family descriptions, roles and skills; `skill_catalog.json` has the
  survey option names.
- `app/src/main/res/values` (and `values-night`) hold the colour, type and theme tokens. The fonts are Space Grotesk
  and DM Sans.
- `ml/` has training, checks and the API.
- `docs/` has the project context, the ML write-up, the design spec and the roadmap.

## Author

Built by Nehemiah Joel Wanjala: the Android app, the machine learning model and its data pipeline, the API and its
deployment.

PathFinder is my capstone for ICS 3202 Artificial Intelligence and ICS 3102 Mobile Application Development in the BSc
Informatics and Computer Science at Strathmore University. Thanks to Godwin at the Careers Office, who gave time for the
interview and is helping find student evaluators.

## Credits

- Skill data: the Stack Overflow Developer Survey 2023, 2024 and 2025, under the Open Database License (ODbL).
- In-demand labels: O\*NET 31.0 data from the US Department of Labor (USDOL/ETA) under CC BY 4.0, adapted for
  PathFinder and not endorsed by USDOL/ETA. O\*NET is a trademark of USDOL/ETA.
- Fonts: Space Grotesk and DM Sans, both under the SIL Open Font License (DM Sans's licence text is in `docs/licenses/`).

## A note on AI assistance

I used AI coding tools while building this project. My course treats submitting generative-AI output as your own
work as a serious offence, so I treat everything here as material I have to understand, run and be able to explain
myself. Report text is written in my own words, and I declare my AI use as the course guidance asks.
