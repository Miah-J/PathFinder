# ML – train and serve

1. Create the environment (Python 3.12):
   `py -3.12 -m venv .venv` then `.venv/Scripts/python -m pip install -r requirements.txt`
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
4. Serve the model from `ml/`: `uvicorn serve:app --host 0.0.0.0 --port 8000` → open http://localhost:8000/docs, try
   `/recommend`. It loads `models/pathfinder_model.joblib` (next to `serve.py`, whatever the working directory; set
   `PATHFINDER_MODEL` to use another file). `GET /health` returns the model version, the six classes and the training
   rows; `POST /recommend` takes the app's answers and returns all six families (contract: `docs/ML_PIPELINE.md` §7).
   Names that match no model column come back in `ignored`; request bodies are never logged. On Azure the start
   command, also run from `ml/`, is `gunicorn -w 2 -k uvicorn.workers.UvicornWorker -b 0.0.0.0:8000 serve:app`.
5. In the app set `USE_DEMO_MODEL` to `false` (app/build.gradle.kts).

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
`docs/ML_PIPELINE.md` §7 ("Study sync"). Two settings, both environment variables (on Azure: App Service settings, never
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
`skills` and `results` are JSON columns (text in SQLite; on PostgreSQL use `skills::jsonb` and `jsonb_array_elements`).
`created_at` is the phone's clock in epoch milliseconds, `received_at` the server's (UTC). Neither the key nor a
request body is ever logged.

Result of the reference run (13 Oct 2026, seed 42): trained on 120,450 rows (2025, 2024 and 2023, every technology
question), 266 features, HistGradientBoosting + sqrt weights, version `2026-10-13-hgb-sqrt-2023-25-allq`. Two held-out sets,
each against its own majority baseline: 2025 rows (6,032) accuracy 72.6%, macro F1 0.499, top-3 93.7% vs 68.9%;
2024 rows (8,752) 78.3%, 0.615, 97.4% vs 72.1%. Full numbers and decisions: `docs/ML_PIPELINE.md` §4–5, raw output
`train_report.txt` and `check_report.txt`.
