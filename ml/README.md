# ML – train and serve

1. `pip install -r requirements.txt`
2. Download the survey: Kaggle `edoardogalli/stack-overflow-annual-developer-survey-2025` → `survey_results_public.csv`.
3. `python train.py --csv survey_results_public.csv --out pathfinder_model.joblib`
   Read the "DevType values NOT used" list it prints and confirm the family mapping in `features.py`.
4. `uvicorn serve:app --host 0.0.0.0 --port 8000` → open http://localhost:8000/docs, try `/recommend`.
5. In the app set `USE_DEMO_MODEL` to `false` (app/build.gradle.kts).

`features.py` is shared by both scripts – change features in one place only. The scripts were smoke-tested on synthetic
survey-shaped data, not on the real CSV. Expect the real run to land near the numbers in docs/ML_PIPELINE.md
(≈74% accuracy, ≈0.52 macro F1, ≈95% top-3 vs a ≈69% majority baseline), slightly different without the Age feature.
