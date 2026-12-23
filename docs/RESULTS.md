# Results

All the models are scikit-learn `HistGradientBoostingClassifier`s trained on the official Stack Overflow Developer
Surveys. Only respondents whose role falls in one of the six families count. A question a year did not ask is treated as
missing, not as "no". Age, gender and country are not used. Every result below is on rows held out from training.

Top-3 is the number I lead with, because the app shows a ranked list rather than a single answer. It needs
its own baseline: most developers in the survey are web developers, so always naming the three biggest families (Web
development, Systems and embedded, Data and AI) already gets about 87% to 88%. The last column is the baseline for plain
accuracy: what you would score by always answering "Web development".

**Study version.** Trained on 120,450 respondents from 2023, 2024 and 2025, with square-root class weights so the smaller
families get found more often.

| Test set | Rows | Top-3 accuracy | Always the three biggest | Accuracy | Macro F1 | Always Web development |
|---|---|---|---|---|---|---|
| 2025 respondents | 6,032 | 93.7% | 87.4% | 72.6% | 0.499 | 68.9% |
| 2024 respondents | 8,752 | 97.4% | 88.0% | 78.3% | 0.615 | 72.1% |

**Play version.** Trained on 134,013 respondents from 2023 to 2026, plus a thinned copy of each so that people with few
skills are scored better. This is the model used when Interests is skipped:

| Test set | Rows | Top-3 accuracy | Always the three biggest | Accuracy | Macro F1 | Always Web development |
|---|---|---|---|---|---|---|
| 2025 respondents | 6,032 | 94.2% | 87.4% | 74.2% | 0.491 | 68.9% |
| 2024 respondents | 8,752 | 97.6% | 88.0% | 80.1% | 0.619 | 72.1% |
| 2026 respondents | 3,391 | 93.2% | 87.2% | 71.8% | 0.459 | 67.5% |

On the 2025 rows that takes the misses from 12.6% down to 6.3% for the study model and 5.8% for the play model. The
baselines are in [ml/check_report.txt](../ml/check_report.txt) and
[ml/experiments/reports/top3-baseline.json](../ml/experiments/reports/top3-baseline.json).

The model used when Interests is answered is scored only on respondents who answered the matching survey question, so its
numbers are not comparable with the table above: top-3 is 97.4% on 2025 rows, 98.0% on 2024 rows and 96.2% on 2026 rows.

**Where it is weak.** Three things to keep in mind:

- **Beginners.** On the 2025 test rows, people with 0 to 2 years of coding are matched correctly 59.0% of the time by the
  study model and 60.7% by the play model, against a 53.8% baseline, on only 117 rows. Their
  top-3 is 87.2% and 85.5%, against 78.6% for always naming the three biggest families. Most students sit in that band.
  The models learned from working developers, so for beginners the suggestions are a rough guide, and I report it that
  way.
- **Small families.** Game and graphics is the hardest to recognise (F1 of 0.27 on 2025 rows for the study model and 0.23
  for the play model).
- **Kenya.** Only 20 Kenyan respondents landed in the 2025 test set, far too few to say anything about Kenya. That is why
  the project also planned a study in which Strathmore students judge their own recommendations ([STUDY.md](STUDY.md)).

The full story, including the public datasets I tried and rejected, every experiment and the robustness checks, is in
[ML_PIPELINE.md](ML_PIPELINE.md). [MODEL_CARD.md](MODEL_CARD.md) has every number for the play
models, and [ml/experiments/LOG.md](../ml/experiments/LOG.md) records each time a test set was looked at.
