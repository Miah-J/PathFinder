# Roadmap, deadlines, status, open decisions

## Deadlines (Aug–Nov 2026 semester)
| When | What | Status (12 Oct 2026) |
|---|---|---|
| 2 Oct | ICS 3202 Deliverable 1 – dataset identification and exploration notebook (`<Dataset>_Exploration.ipynb`), GitHub repo **`SemProject_MLEngine`** (public, other members fork), link on e-learning | Should be done – confirm |
| 28 Sep – 6 Oct | CATs | – |
| Research Methodology | Team Assessment 1 (problem statement presentation + one-page brief) | Done |
| Research Methodology | Design Clinic brief + 90-second pitch | Done |
| Week 11 / Week 12 (early Nov) | Retrofit lab / Room lab (ICS 3102) | App already uses both |
| by 13 Nov | ICS 3202 Deliverable 2 – model selection and implementation progress check (7%) | To do |
| mid Nov (before 16 Nov) | Phase 2 user evaluation with 20–30 Strathmore students via Careers Office | To do |
| 16–25 Nov | ICS 3202 Deliverable 3 – results presentation (10%) | To do |

D1 rules from the lecturer: explore the dataset **as is** (no dropped rows/columns – that's cleaning, later).
Answers prepared: 49,123 rows × 170 columns; dtypes 119 object, 50 float64, 1 int64 (ResponseId); not complete
(4,381,372 missing cells, 52.47%); df_sample = first 15 + last 20 rows (35 × 170).
Kaggle source used: `kagglehub.dataset_download("edoardogalli/stack-overflow-annual-developer-survey-2025")`
(community re-upload; original source is the official Stack Overflow survey site — say so).

## Next tasks (suggested order)
1. **Build the Android app.** Generate Gradle wrapper, `assembleDebug`, fix compile errors, run on an emulator.
   Walk every screen and state (empty, loading, error, offline, saved, feedback, share).
2. **Reproduce the ML results** with `ml/train.py` (verify the DevType mapping prints no surprises), commit the notebook
   version to `SemProject_MLEngine` for Deliverable 2. Compare LR / RF / HGB. Report accuracy, macro F1, top-3, per-class
   F1, confusion matrix, accuracy by experience band, Kenya-subset accuracy.
3. **Serve the model** with `ml/serve.py`; set `USE_DEMO_MODEL=false`; confirm labels match `careers.json`.
4. **Phase 2 evaluation kit:** questionnaire (Likert + open questions, include "Is this career available in Kenya?
   yes/no/not sure" and a free-text box), consent form, ethics paperwork, feedback export from Room.
5. **Deliverable 3 deck:** model comparison table, imbalance experiments (inverse vs sqrt weights vs undersampling),
   top-3 headline, experience-band limitation, offline functional test (screenshots table), evaluation results.

## Open decisions
- Question 13 vs 14 (when the idea was revealed in the interview) – make consistent.
- Mixed-methods label vs Likert-only Phase 2 (see PROJECT_CONTEXT §4).
- **Drop `Age` from features?** Earlier exploratory runs used Age; the app does not ask for it and it is a demographic
  (bias risk). Recommended: train **without Age** so features = app inputs, and re-report numbers.
- Extra skill columns (tools, misc tech, OS, embedded) gave +1 pt accuracy / +2 pts macro F1 in exploration, but the app
  would need to ask them. Decide: keep app simple (4 skill groups) or add a 5th tab.
- Add optional free-text "Tell us more" to the feedback flow (supports the qualitative phase).
- Citation style APA vs IEEE.

## Future work (for the report)
- Weight/re-rank recommendations by Kenyan labour-market demand (KLMIS, scraped job ads) – Godwin's request.
- Collect a Kenyan dataset with the same survey questions; retrain and compare global vs local.
- Merge 2023–2025 surveys to strengthen rare families (watch for schema drift and year artefacts).
- Try `LanguageWantToWorkWith` as an aspiration signal for students.

## Other artefacts from earlier work (outside this repo)
- Claude design canvas with Drafts 1–3 (claude.ai artifact "PathFinder – App UI/UX").
- Figma file "PathFinder – Draft 3 (Route map)": https://www.figma.com/design/vAmBfvsOAlK976rxNQWSvQ
  (pre-polish snapshot of Draft 3; Figma Starter plan has a monthly MCP call limit).
- Earlier Figma files "PathFinder – App Designs" (teal v1) and "PathFinder v2" (tokens/components only).
- Research Methodology deliverables: slides, one-page problem brief (Word), synthesis matrix (Word).
