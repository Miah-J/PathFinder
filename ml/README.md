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

Result of the reference run (13 Oct 2026, seed 42): trained on 120,450 rows (2025, 2024 and 2023, every technology
question), 266 features, HistGradientBoosting + sqrt weights, version `2026-10-13-hgb-sqrt-2023-25-allq`. Two held-out sets,
each against its own majority baseline: 2025 rows (6,032) accuracy 72.6%, macro F1 0.499, top-3 93.7% vs 68.9%;
2024 rows (8,752) 78.3%, 0.615, 97.4% vs 72.1%. Full numbers and decisions: `docs/ML_PIPELINE.md` §4–5, raw output
`train_report.txt` and `check_report.txt`.
