# ML – train and serve

1. Create the environment (Python 3.12):
   `py -3.12 -m venv .venv` then `.venv/Scripts/python -m pip install -r requirements.txt`

   `requirements.txt` sets floors, not pins (scikit-learn is the one pin), so a new environment takes the newest releases.
   The reference run (13 Oct 2026, Python 3.12.10, `pip freeze`) used pandas 3.0.6, numpy 2.5.4, scikit-learn 1.9.1,
   fastapi 0.143.0, starlette 1.7.0 and httpx2 2.13.1. The committed bundle was pickled with pandas 3.0.6 and numpy 2.5.4
   (its `lift` table has pandas 3's `str` index), so load it with pandas 3 or newer. The floors are the oldest versions
   checked: pandas 3.0.0, numpy 2.0.0, fastapi 0.133.0 and starlette 1.2.0 pass `pytest tests` (171 passed, 2 skipped).
   fastapi 0.133 is the first release that allows starlette 1.x, and starlette 1.2 is the first whose `TestClient` works
   with httpx2 (the package `requirements.txt` asks for, not httpx). Azure installs `requirements.txt` on every deploy, so
   an unpinned package moves to its newest release then. To freeze the API for the study, copy the versions above into
   `requirements.txt` as `==` pins and commit.
2. Download the survey from Stack Overflow's official archive (StackExchange/Survey on GitHub, 141 MB):
   ```bash
   curl -L -o survey_results_public.csv https://media.githubusercontent.com/media/StackExchange/Survey/main/packages/archive/2025/results.csv
   curl -L -o survey_schema.csv https://media.githubusercontent.com/media/StackExchange/Survey/main/packages/archive/2025/schema.csv
   ```
   Check it is the same file the reported numbers came from:
   SHA-256 `2d1f65308877282edfb4470520eabbc08cb499118432a3dcec6a66c086aa2baa` (49,191 rows × 172 columns).
   The Kaggle re-upload (`edoardogalli/stack-overflow-annual-developer-survey-2025`) is a different, smaller copy
   (49,123 × 170) – don't train on it.
   **Earlier years** (multi-year training and `experiments/all_questions.py`): the same archive, same licence (ODbL).
   The files are gitignored; check size and SHA-256 after downloading.
   ```bash
   curl -L -o survey_2024.csv https://media.githubusercontent.com/media/StackExchange/Survey/main/packages/archive/2024/results.csv
   curl -L -o survey_2023.csv https://media.githubusercontent.com/media/StackExchange/Survey/main/packages/archive/2023/results.csv
   ```
   | File | Size (bytes) | SHA-256 |
   |---|---|---|
   | `survey_2024.csv` | 159,525,875 | `7f2c2dbf6989d00b80a7351de4bb3af4b52b21cc52d5c947891bbc4f4e5cbe49` |
   | `survey_2023.csv` | 158,626,799 | `828874a3cf0fa1bbb4c3da6a87e5822b8563bbc04b21f9869479480dbcff410c` |
   | `survey_2022.csv` | 108,829,270 | `adcbfc17e2a91bb8fe5e09665c55e20df3b5b7c69f2cdbad1f6c3771e220f034` |
   | `survey_2021.csv` | 81,101,949 | `1ba4560d4cf84756ad7d0f88f796a1cf5c0abded14e7637fa4e7db3bcd3b5126` |

   The 2021 and 2022 files (same URL pattern, `2022` and `2021` in place of `2024`) are only read by variant D of
   `experiments/all_questions.py --with-2021-2022`. Each size and hash is the one in the archive's Git LFS pointer file
   (`https://raw.githubusercontent.com/StackExchange/Survey/main/packages/archive/<year>/results.csv`).

   **2026, for scoring only** (never trained on; ML_PIPELINE 4e). Its archive file has a different name. Keep it outside
   the repository and pass its path to `evaluate.py --csv-2026`, which refuses any other hash:
   ```bash
   curl -L -o survey_2026.csv https://media.githubusercontent.com/media/StackExchange/Survey/main/packages/archive/2026/survey_results_public.csv
   ```
   | File | Size (bytes) | SHA-256 |
   |---|---|---|
   | `survey_2026.csv` | 122,407,316 | `ad520b4d5d71f240141e63f0d6f81a3b1898cbdc69efe9ea985496533b15fc2c` |

   30,903 rows x 212 columns. Columns and some values are renamed and respondents chose which technology sections to
   answer; `features.py` maps both (`YEAR_COLUMN_RENAMES`, `YEAR_SECTIONS`).
3. Train the shipped model (about a minute). `--csv` is the 2025 file, `--extra-csv` the earlier years from the table above:
   ```bash
   python train.py --csv survey_results_public.csv --extra-csv survey_2024.csv survey_2023.csv \
       --questions all --older-weight 1.0 --version 2026-10-13-hgb-sqrt-2023-25-allq | tee train_report.txt
   ```
   It writes `models/pathfinder_model.joblib` (committed: the API serves this file, so a retrain is a new version string and
   a new commit) and `metrics.json` (gitignored). `--questions 2025 --older-weight 0.5` trains variant B of
   `experiments/all_questions.py` (the fallback); `--questions 2025` without `--extra-csv` trains the 2025-only model of
   ML_PIPELINE 4a. Add `--compare` (a few more minutes) to also fit Logistic Regression, Random Forest and the other HGB
   weightings on the same split and print their scores on both test sets (ML_PIPELINE 4g); the output is otherwise the same. The committed `train_report.txt` was made with `--compare`.
   Read the "DevType answers NOT used" lists – the family mapping lives in `features.py`.
   Then audit the saved model (a few minutes, it trains six more models): `python check_model.py | tee check_report.txt`.
   It rebuilds the data from the files named in the bundle, refuses to run if their SHA-256 differs, and exits with
   status 1 if the re-score does not equal the train report. Run the unit tests (the API ones use the committed bundle) with `python -m pytest`.
   Only load a joblib bundle your own team trained (joblib is pickle).

   **After a retrain** (a new version string, new rows or new columns), regenerate what the app and the tests carry. From `ml/`:
   1. `python export_catalog.py --model models/pathfinder_model.joblib --app ../app` rewrites `skill_catalog.json` (the
      options, the model version and the training rows) and each family's `common_skills` in `careers.json`.
   2. `python check_model.py --data-dir <folder with the survey CSVs> --export-calibration ../app/src/main/assets/calibration.json --calibration-only`
      rewrites the score bands behind "How to read your scores" (how often the top family was right at each shown score, from the
      2025 test rows, and the 0-2 years figure). It re-scores the saved model first and takes about half a minute.
   3. If `ml/onet/Software Skills.txt` is downloaded (see "In-demand labels"):
      `python onet_demand.py --onet "onet/Software Skills.txt" --app ../app`, so every `in_demand` entry is still a catalog option.
   4. Update the version string and the training-row count pinned in `test_health_reports_version_and_train_rows`
      (`tests/test_api.py`).
   5. `python -m pytest`. `test_generated_files_are_current` fails if step 1 was skipped and
      `test_the_shipped_calibration_file_describes_the_shipped_model` if step 2 was, and a manual `az webapp deploy`
      does not run the tests, so run them first.
   6. Commit the bundle, `skill_catalog.json`, `careers.json`, `calibration.json` and the test change together.
   7. Rebuild the APK if `skill_catalog.json` changed. The catalog records the model version and training rows, so a new
      version always changes it. An app that is not rebuilt keeps working, but it shows the old row count in the footnote of
      the Matches loading state, and if the columns changed it cannot pick the new options and still sends removed ones (the server lists
      them under `ignored`).
4. Serve the model from `ml/`: `uvicorn serve:app --host 0.0.0.0 --port 8000` → open http://localhost:8000/docs, try
   `/recommend`. It loads `models/pathfinder_model.joblib` (next to `serve.py`, whatever the working directory; set
   `PATHFINDER_MODEL` to use another file). `GET /health` returns the model version, the six classes and the training
   rows; `POST /recommend` takes the app's answers and returns all six families (contract: `docs/ML_PIPELINE.md` §7).
   Names that match no model column come back in `ignored`; request bodies are never logged. On Azure the start
   command, also run from `ml/`, is
   `gunicorn -w 2 -k uvicorn.workers.UvicornWorker --timeout 120 -b 0.0.0.0:8000 serve:app` (see "Azure deploy").
5. To try the app against your local server, set `pathfinder.apiBaseUrl=http://10.0.2.2:8000/` in the app's
   `local.properties` (the emulator's address for your computer). Without it the app calls the API on Render.

`features.py` is shared by both scripts – change features in one place only.

## In-demand labels (O\*NET)
On the Career family screen, a "Skills to build next" row gets the label "In demand in US job ads" when its skill is in
that family's `in_demand` list in `careers.json`. `onet_demand.py` writes those lists from O\*NET 31.0 "Software Skills"
(named "Technology Skills" before release 30.3): the catalog options O\*NET flags Hot Technology or In Demand for the
family's occupations. Web Developer is 15-1254.00, Data/AI 15-2051.00 and .01, DevOps/Cloud 15-1244.00 and 15-1299.08,
Systems/Embedded 17-2061.00, Game/Graphics 15-1255.01, and Mobile Developer 15-1252.00 (Software Developers, since
mobile has no code of its own). Product names match a catalog option ignoring case, or through the hand-checked
`ALIASES` table in the script ("Oracle Java" is Java); a product with no clear catalog option is left out. It is a US
signal, and the label says so. Hot Technology is the same for every occupation that lists a product, so it marks skills
in demand across US job ads; In Demand is specific to the occupation.

The O\*NET files are not in the repository. Download the text database `db_31_0_text.zip` (13,183,034 bytes, SHA-256
`6883548adf5fde64cf6f801b35d15519c9225f2732c3cab0e281c652d16b23a9`) from https://www.onetcenter.org/database.html, put
`Software Skills.txt` in `ml/onet/` (gitignored), then run from `ml/` after any `export_catalog.py` run:
```bash
python onet_demand.py --onet "onet/Software Skills.txt" --app ../app
```
It only inserts or replaces the `in_demand` arrays; `export_catalog.py` in turn leaves them alone. It prints the products
O\*NET flags that match no catalog option, which is where to look when extending `ALIASES`.

Attribution (required by the licence, also shown in the app under the labels): This product includes information from
the O\*NET 31.0 Database by the U.S. Department of Labor, Employment and Training Administration (USDOL/ETA). Used under
the CC BY 4.0 license. The PathFinder team has modified all or some of this information. USDOL/ETA has not approved,
endorsed, or tested these modifications. O\*NET® is a trademark of USDOL/ETA.

## Study sync (Phase 2)
`POST /study/sync` (`study_api.py`, `study_db.py`, mounted by `serve.py`) receives the runs and "does this match feel right?"
answers of the 20–30 evaluation participants who entered a study code in the app. Contract, limits and status codes:
`docs/ML_PIPELINE.md` §7 ("Study sync"). Two settings, both environment variables (on Render: the service's Environment tab; on the Azure backup: App Service settings; never
in the repo, the chat or code):

| Variable | Meaning |
|---|---|
| `STUDY_API_KEY` | The value the app sends in the `X-PathFinder-Key` header. Unset or empty: every `/study/sync` request is 503 and the study database is not touched (a plain `/recommend` run makes no `study.db`). Wrong or missing header: 401. |
| `DATABASE_URL` | SQLAlchemy URL of the study database. Default `sqlite:///` + `study.db` beside `serve.py` (gitignored). Production: `postgresql+psycopg://user:pass@host:5432/pathfinder?sslmode=require` (a plain `postgresql://` URL is read as the same). |

The app sends the key only if it was built with `pathfinder.studyKey` in `local.properties` (see the main README); other
builds never sync.

The tables `study_runs` and `study_feedback` are created when the server starts (and on the first sync if the database was
not reachable then); there are no migrations. Try it locally, then read the rows back:
```bash
STUDY_API_KEY=local-test-key uvicorn serve:app --port 8000          # bash; in PowerShell set $env:STUDY_API_KEY first
curl -X POST localhost:8000/study/sync -H "X-PathFinder-Key: local-test-key" -H "Content-Type: application/json" \
     -d '{"participant_code": "P07", "feedback": [{"uuid": "9c1d7a52-5b0e-4f3a-a6c8-0d2e4f6a8b10", "career": "Data/AI", "fits": true, "created_at": 1760000100000}]}'
python -m sqlite3 study.db        # SQLite shell (Python 3.12+); on PostgreSQL use psql with the same URL minus "+psycopg"
```
```sql
-- who has synced, and when last
SELECT participant_code, count(*) AS runs, max(received_at) AS last_sync FROM study_runs GROUP BY participant_code ORDER BY 1;
-- current feedback only: an answer the student later changed is kept but marked deleted
SELECT participant_code, run_uuid, career, fits, reason, created_at FROM study_feedback WHERE NOT deleted ORDER BY participant_code, created_at;
```
Rows are replaced when the same `uuid` is sent again, with one exception: **deletion is final**. Once a feedback row is
stored with `deleted` true, a later copy with `deleted` false does not bring it back, and a student's changed answer is
always a new row with a new `uuid`. So `WHERE NOT deleted` is each student's current answers.

**Analysing the feedback.** "Stop sharing" in the app cancels any sync that is still waiting, so an answer a student
changed just before stopping may stay live on the server as their earlier answer. The change itself (the earlier answer's
deletion and the new answer) stays on the phone, unsent but still carrying the student's code, so joining again with the
same code sends it. Without that, treat the latest feedback per participant and family (by `created_at`, the phone's
clock) as the answer, and a deleted latest row as no answer:
```sql
SELECT participant_code, career, fits, reason, created_at FROM (
  SELECT *, row_number() OVER (PARTITION BY participant_code, career ORDER BY created_at DESC) AS n FROM study_feedback
) AS latest WHERE n = 1 AND NOT deleted ORDER BY participant_code, career;
```
The query is standard SQL for SQLite and PostgreSQL (tried on SQLite). The study key is compiled into the participant
APK, so when cleaning the data also compare `received_at` with the session times (main README, "Participant builds need
the study key").

`skills` and `results` are JSON columns (text in SQLite; on PostgreSQL use `skills::jsonb` and `jsonb_array_elements`).
`created_at` is the phone's clock in epoch milliseconds, `received_at` the server's (UTC). Neither the key nor a
request body is ever logged.

Result of the reference run (13 Oct 2026, seed 42): trained on 120,450 rows (2025, 2024 and 2023, every technology
question), 266 features, HistGradientBoosting + sqrt weights, version `2026-10-13-hgb-sqrt-2023-25-allq`. Two held-out sets,
each against its own majority baseline: 2025 rows (6,032) accuracy 72.6%, macro F1 0.499, top-3 93.7% vs 68.9%;
2024 rows (8,752) 78.3%, 0.615, 97.4% vs 72.1%. Full numbers and decisions: `docs/ML_PIPELINE.md` §4–5, raw output
`train_report.txt` and `check_report.txt`.

## Render (main host)
The API and the study database run on Render: the web service at https://pathfinder-xwsf.onrender.com/ (free tier, so it sleeps when idle and
takes about 40 seconds to wake) and a Render PostgreSQL database. `STUDY_API_KEY` and `DATABASE_URL` are set in the
service's Environment tab. They moved here from Azure when the Azure for Students credit ran out.

## Azure deploy
The first deployment, still running as a backup. The API and the study database ran on Nehemiah's Azure for Students
subscription (set up 13 Oct 2026), all in resource
group `pathfinder-rg`, region South Africa North (the closest of the five regions the subscription allows):

| Resource | Name | Size | Cost |
|---|---|---|---|
| App Service plan | `pathfinder-plan` | B1 Linux | about $17.74 a month from the $100 credit |
| Web app | `pathfinder-api-ke` → https://pathfinder-api-ke.azurewebsites.net/ | Python 3.12, Always On, HTTPS only, TLS 1.2+, FTP off, HTTP logging off | in the plan |
| PostgreSQL flexible server | `pathfinder-db-ke`, database `pathfinder` | Burstable B1ms, 32 GB, PostgreSQL 17, no HA, 7-day local backups, firewall: Azure services only | Expected to be covered by the Azure for Students free offer (750 h a month of B1ms and 32 GB for 12 months); confirm in Azure Cost analysis |
| Managed identity | `pathfinder-deploy` | Website Contributor on the web app only | free |
| Budget (subscription) | `pathfinder-monthly` | emails the account owner at $20 actual or forecast in a month | free |

Start command (App Service setting, not a file):
`gunicorn -w 2 -k uvicorn.workers.UvicornWorker --timeout 120 -b 0.0.0.0:8000 serve:app`. A worker needs about 30 s to
start on B1 (mostly importing pandas and scikit-learn), and gunicorn kills one that hasn't started within `--timeout`,
so the default 30 s left no margin. `--timeout 120` covers that plus the 10 s database connect timeout.
App settings: `SCM_DO_BUILD_DURING_DEPLOYMENT=true` (App Service installs `requirements.txt`),
`PATHFINDER_MODEL=models/pathfinder_model.joblib`, `DATABASE_URL` and `STUDY_API_KEY`. The last two are secrets: they
live only in App Service settings. Read one back when you need it (for the app's `local.properties`
`pathfinder.studyKey`, or to query the database) with
`az webapp config appsettings list -g pathfinder-rg -n pathfinder-api-ke --query "[?name=='STUDY_API_KEY'].value" -o tsv`.
Never paste them into the repo, a chat or an issue.

**Redeploy by hand** (Azure CLI, signed in with `az login`), from the repository root. `git archive` packs committed
files only, so survey CSVs, `.venv`, `study.db` and caches can never be uploaded – commit first:
```bash
git archive --format=zip -o api.zip HEAD:ml
az webapp deploy -g pathfinder-rg -n pathfinder-api-ke --src-path api.zip --type zip --async true --track-status true
curl https://pathfinder-api-ke.azurewebsites.net/health
```
App Service builds the environment on each deploy (3 to 5 minutes), then restarts the site (1 to 2 more). Keep
`--async true`: without it the command holds one request open for the whole build, and Azure's front end ends it with
a 504 after about 230 s even though the deploy carries on and succeeds. Don't change app settings or the start command
while a deploy is building: every change restarts the site, and a restart mid-build starts it on a half-replaced
environment (`No module named 'uvicorn'`) until the build finishes. A new model is a new
`models/pathfinder_model.joblib` and a redeploy – no new APK as long as the catalog is unchanged (see "After a retrain"
under step 3: a new version string changes the catalog's version and row count).

**Automatic deploys** (`.github/workflows/deploy-api.yml`): on a push to `main` that touches `ml/**` (except
`ml/README.md`, `ml/tests/**` and `ml/experiments/**`, which the server does not use), or by hand from the Actions tab
("Run workflow"). Editing the workflow file itself does not deploy. It runs the tests, packs `ml/` the same way and
deploys. It only works once the workflow file is on `main` – GitHub runs push and manual triggers from the default
branch. **Don't push `ml/` changes to `main` during a study session**: every deploy restarts the site, and new matches
fail for a minute or two while it comes back. The workflow signs in with OpenID Connect as the
managed identity `pathfinder-deploy`, whose two federated credentials trust only `main`: `github-main` for the subject
`repo:Miah-J/PathFinder:ref:refs/heads/main`, and `github-main-ids` for the ID-based form GitHub now sends,
`repo:Miah-J@176674854/PathFinder@1416196300:ref:refs/heads/main`. The first automatic deploy, on 5 Nov 2026, needed the
second one.
Repo secrets `AZURE_CLIENT_ID`, `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID` (IDs, no password) are set with `gh secret set`.
Why not the usual alternatives: a publish profile needs SCM basic authentication, which new App Services have off (and
it stays off); an Entra app registration is blocked because the Strathmore tenant does not let users register apps.

**Read the study data.** The database only accepts connections from Azure. Open it to your own IP for the session and
close it again:
```bash
az postgres flexible-server firewall-rule create -g pathfinder-rg -s pathfinder-db-ke -n me-temporary --start-ip-address <your IP> --end-ip-address <your IP>
psql "<DATABASE_URL without +psycopg>"          # the queries in "Study sync" above
az postgres flexible-server firewall-rule delete -g pathfinder-rg -s pathfinder-db-ke -n me-temporary --yes
```
Without the rule a connection from your machine is not refused, it just hangs until it times out: the firewall drops
it silently. The server gives up on such a connection after 10 s (`study_db.CONNECT_TIMEOUT`), which keeps a worker's
start well inside the 120 s boot limit, so a blocked database never stops `/recommend` from starting.
The admin password is inside `DATABASE_URL`; reset it with `az postgres flexible-server update -g pathfinder-rg
-n pathfinder-db-ke --admin-password ...` and then update the `DATABASE_URL` setting to match.

**Logs:** `az webapp log tail -g pathfinder-rg -n pathfinder-api-ke` shows the server's output. Request logging is off on
purpose (the privacy rules): the API never stores what a student sends.

**After the study:** export the study tables, then `az group delete -n pathfinder-rg` removes everything at once
(irreversible) and `az consumption budget delete --budget-name pathfinder-monthly` removes the alert.
