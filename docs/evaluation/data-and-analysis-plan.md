# Data handling and analysis plan (DRAFT)

> **DRAFT.** Khillon and the team rewrite this in their own words and agree it with the ethics reviewer. Analysis
> choices marked [DECIDE] depend on the method decision in `README.md`.

## 1. What is collected, where it lives, who can see it
| Data | Where | Identified by | Who can read it | Deleted |
|---|---|---|---|---|
| App runs: skills, education, years of coding, six family scores, model version, times | Azure PostgreSQL, South Africa North, table `study_runs` | study code | the three team members **[CHECK]** and supervisor | by [FILL: date] with the Azure resources (`ml/README.md`, "After the study") |
| "Does this match feel right?" answers and reasons | same database, table `study_feedback` | study code | as above | as above |
| Questionnaire answers | **[DECIDE]** paper in [FILL: locked place], or an online form (name the tool in the consent form) | study code | team | [FILL: date] |
| Interview notes **[DECIDE]** audio | [FILL] | study code | team | [FILL: date] |
| Code sheet (`code-sheet.csv`, filled in) | team drive [FILL], not in this repository | study code | team | [FILL: date] |
| Signed consent forms | paper, [FILL: locked place], apart from everything above | name | team | as the ethics approval requires [CHECK] |

The study code is the only link between the app data, the questionnaire, the notes and the code sheet. Names appear only
on consent forms. Never commit filled-in sheets, exports or notes to the repository.

## 2. Exporting the app data
Follow `ml/README.md`: "Read the study data" (open the database to your own IP, connect, close it again) and "Study sync"
(the queries). Save each export as a CSV with the date in the file name.
1. Runs: `SELECT * FROM study_runs` for the codes P01-P30.
2. Answers: the "latest answer per participant and family" query under "Analysing the feedback". A student who changed
   an answer has an older row marked `deleted`; the query keeps their final answer.
3. Remove test rows (code `P00`) and any row whose `received_at` falls outside a session window (the study key is inside
   the participant APK, so stray rows are possible; main README, "How far the key protects").
4. Remove every row of a participant who withdrew, here and in the questionnaire and notes; record the date on the code
   sheet.

## 3. Cleaning rules
- A participant's result is the run their questionnaire refers to (the families and percentages they copied in part B).
  If a participant ran matching more than once, keep that run and note the others.
- Exclude a participant from an analysis only for a stated reason (withdrew, no consent, did not finish the
  questionnaire); report how many and why.
- Do not change or "correct" a participant's answers.

## 4. Measures
| Measure | Source | Summary |
|---|---|---|
| Perceived accuracy of the top match (primary) | questionnaire B1 for family 1 | median and spread; count and % rating 4 or 5 |
| Perceived accuracy of the top three | B1 for families 1-3 | % of participants with at least one of the three rated 4 or 5 (the student-side counterpart of top-3 accuracy) |
| In-app judgement | `study_feedback` latest answers | % "Yes, it fits" for families 1-3; reasons for "Not really" |
| Skills versus interest | B1 compared with B2 | where they differ, and in which direction |
| Availability in Kenya | B3 | yes / no / not sure per family |
| Usefulness and ease of use | C1-C7 | median and spread per item |
| Open answers [DECIDE] and interviews | D1-D3, notes | themes (section 6) |

With 20-30 participants, report counts beside every percentage, use medians for Likert items, and do not run significance
tests unless the lecturer asks for them. Say "is associated with", never "causes".

## 5. Linking Phase 1 and Phase 2 (the integration point)
Phase 1 measured the model on held-out survey respondents: overall accuracy, top-3 accuracy, per-family F1 and accuracy
by years of coding, each against a majority baseline (`docs/ML_PIPELINE.md` §4, `ml/figures/`). It showed which families
the model predicts worst and that the 0-2 years band is the weakest. Phase 2 uses that in two places:
1. **Sampling:** students whose top match is a weak family are deliberately included (`session-script.md`).
2. **Analysis:** a joint display, one row per family, puts the two phases side by side.

| Family | Phase 1 F1, 2025 test set | Phase 1 recall | Phase 2 participants with this top match (n) | % rating B1 4-5 | % "Yes, it fits" in app | Main themes |
|---|---|---|---|---|---|---|
| Web Developer | | | | | | |
| Data/AI | | | | | | |
| DevOps/Cloud | | | | | | |
| Systems/Embedded | | | | | | |
| Mobile Developer | | | | | | |
| Game/Graphics | | | | | | |

Fill the Phase 1 columns from `ml/figures/per_family.csv`, written by `ml/figures/per_family_f1.py`. Add a second display
by years of coding (questionnaire A4 against the Phase 1 band figure). Read the tables for agreement and disagreement:
for example, a family the model handles poorly on survey data but that students rate as accurate, or the reverse, and
what the themes say about why.

## 6. Qualitative analysis [DECIDE: Option A uses D1-D3 only; Option B adds interviews]
- Thematic analysis in the six phases of Braun and Clarke (2006): read everything, code, group codes into themes,
  review, name, write up with short quotes.
- Start from `qual-codebook.csv` (codes taken from the app's reasons and the research question) and add codes that come
  from the data. Two team members code the same 5 responses independently first and compare, then agree the codebook.
- Quotes carry neither name nor study code in anything written up.

## 7. What this evaluation cannot show
From `docs/PROJECT_CONTEXT.md` §4: whether students end up in better careers; that the model is accurate for students
(it is trained on working developers); anything causal; ground truth (students' judgement is perceived accuracy); and
anything beyond Strathmore computing students. Any statement about the Careers Office's workload needs Godwin's own
figures and agreement; the interview found no records exist.

## 8. After the study
Export the final tables, then delete the Azure resources (`ml/README.md`, "After the study") and the other copies on the
dates set above. Record the deletion date in the report.
