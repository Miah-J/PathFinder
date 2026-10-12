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
3. `python train.py --csv survey_results_public.csv --out pathfinder_model.joblib`
   Prints the full report (also worth saving: `... | tee train_report.txt`) and writes `metrics.json`.
   Read the "DevType values NOT used" list – the family mapping lives in `features.py`.
4. `uvicorn serve:app --host 0.0.0.0 --port 8000` → open http://localhost:8000/docs, try `/recommend`.
5. In the app set `USE_DEMO_MODEL` to `false` (app/build.gradle.kts).

`features.py` is shared by both scripts – change features in one place only.

Result of the reference run (13 Oct 2026, seed 42): 30,159 usable rows, 152 features, chosen model
HistGradientBoosting + sqrt weights: accuracy 73.0%, macro F1 0.496, top-3 93.7% vs a 68.9% majority baseline.
Full numbers and decisions: `docs/ML_PIPELINE.md` §4–5, raw output `train_report.txt`.
