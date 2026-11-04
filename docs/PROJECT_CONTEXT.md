# Project context – research, stakeholder, literature, academic requirements

## 1. Problem (from the stakeholder)
In-person interview with **Godwin, Careers Office Administrator, Strathmore University**: 20 questions in five areas
(current process, evidence the problem exists, what useful guidance needs, alternatives, evaluation).
The team held back its own idea until late in the interview, at question 13 or 14 (**the slides and the brief disagree;
pick one and use it everywhere**). Godwin gave permission to be named and quoted.

Findings:
- Students ask which careers or technology specialisations to pursue. The office asks what they want to do and
  advises them to "start from where they are" (background and experience).
- The office records only **name, year of study and course**. No questionnaire, checklist or digital assessment tool.
  Staff review the CV and judge the student in conversation.
- No method for telling apart a student who **lacks experience** from one who **lacks interest** (Q11).
- Students who seek work-based learning (WBL) guidance **late miss suitable placements** (Q5, Q8) — the only cost named.
- Frequency: "often", "many computing students" — **no records, no numbers** (Q7, Q9). Never invent a figure.
- Godwin's bar (Q15): recommendations should **reflect IT job-market conditions**, be accurate and user-friendly.
- Q19: the office will **review sample recommendations and help identify evaluators** via proper channels.

## 2. Problem statement (provisional, narrowed to what the dataset supports)
*Note (13 Oct 2026), for §2–4: the wording below still says "offline", but the app now needs a connection for new matches. See the first open decision in `ROADMAP.md` before reusing it.*

> Computing students at Strathmore choose their technology specialisation without any structured assessment of their
> technical skills, because the Careers Office advises through unstructured conversation and collects only a student's
> name, year of study and course, with no instrument for relating a student's skills to the technology roles available
> in the job market.

Five-part version (context, problem, gap, consequence, purpose), short:
> Computing students at Strathmore choose a technology specialisation with no structured assessment of their skills —
> the Careers Office advises through conversation and records only a student's name, year of study and course. Career
> recommendation systems exist, but each was tested only in the country where it was built and each needs a connection.
> However, it is not known to what extent a model trained on global developer survey data can produce recommendations
> that Strathmore computing students judge accurate, when delivered on a phone that works offline. Without this, students
> keep choosing on impressions, and those who seek guidance late miss suitable placements. This study therefore
> investigates whether such a model can recommend technology career paths that Kenyan computing students judge accurate,
> by developing an offline Android application and evaluating it with students and the Careers Office.

## 3. Research gap sentence
> It is not known to what extent a career recommendation model trained on global developer survey data can produce
> technology-career recommendations that Strathmore computing students and the Careers Office judge accurate, when
> delivered on a mobile phone that works offline.

Gap type: **Context**, with an element of **Absence** (no reviewed system reports offline mobile delivery).

## 4. Research design (Design Clinic brief)
- **Question:** To what extent can a classification model trained on global developer survey data produce
  technology-career recommendations that Strathmore computing students and the Careers Office judge accurate, when
  delivered through an offline Android app?
- **Design:** Design science research, evaluated through a mixed-methods design (**QUAN → qual**, explanatory
  sequential), **cross-sectional**. Kothari axis: hypothesis-testing in spirit; named by primary function (build and evaluate).
- **Why:** the verb "to what extent" asks how well an artefact performs → it must be built, then measured.
  Phase 1 (quantitative): model accuracy on held-out survey data. Phase 2: students judge recommendations.
  **Integration point:** Phase 1 shows which families the model predicts badly; Phase 2 deliberately samples those.
- **Rejected:** (a) descriptive cross-sectional survey of how students choose — describes the problem but cannot
  evaluate an artefact; (b) controlled experiment app vs Careers Office — cannot randomise career advice, outcomes take years.
- **Population / unit / sampling:**
  - Phase 1: 30,159 survey respondents with a usable role (official 2025 file); unit = respondent; whole archival
    dataset, 80/20 stratified split (24,127 train / 6,032 test). Since 13 Oct 2026 the shipped model also trains on the
    2024 and 2023 surveys (135,234 usable rows) and is scored on two test sets, 2025 (6,032 rows) and 2024 (8,752 rows);
    see ML_PIPELINE §4d–4e.
  - Phase 2: Strathmore computing students, years 3–4, plus the Careers Office; unit = one student's judgement of their
    recommendation set; **purposive** sample of 20–30 covering different skill profiles (weak families included).
- **Baselines:** majority class, always Web Developer (68.9% on the 2025 test rows and 72.1% on the 2024 test rows, so each
  test set is scored against its own); published figures 70.47% (Al-Dossari et al., 2020) and 85% (Siswipraptini et al.,
  2024) — different tasks, not directly comparable; current practice (unstructured conversation).
- **Cannot tell us:** whether users end up in better careers (cross-sectional); that the model is accurate for
  students (trained on experienced developers — report by experience band); anything causal ("is associated with",
  never "causes"); ground truth (student judgement = perceived accuracy); generalisation beyond Strathmore computing students.
- **Biggest risk:** app must exist before evaluation, Retrofit/Room taught weeks 11–12, evaluation must finish before
  16 Nov. Mitigation: build API + core screens in October; fallback = pre-generated recommendation sets on screen.
  Also start ethics clearance for student participants early.
- **Open decision:** if Phase 2 is only a Likert questionnaire it is quantitative and "mixed methods" is weak. Either add
  open-ended questions + short interviews (the app's "What feels off?" follow-up helps; consider an optional free-text box),
  or drop the "mixed" label. Be consistent.

## 5. Kothari's five components
- Organisation: Strathmore Careers Office and the computing students it advises.
- Objective: a structured starting point for choosing a technology specialisation, grounded in evidence.
- Alternative means: one-to-one guidance, career fairs and guest lectures, written guides/blogs, a mobile recommender.
- Doubt: whether a model trained on global developer data gives recommendations Kenyan students judge accurate.
- Environment: a Kenyan university careers office with no assessment instrument; students with intermittent connectivity.

## 6. Alternatives considered and scope
Rejected: weighting by Kenyan hiring demand (Godwin asked; no usable local demand data — future work; KLMIS
labourmarket.go.ke publishes only aggregate PDFs); training on a Kenyan student dataset (none exists; collecting one
doesn't fit the timeline — future work using the same survey questions); a web app (assumes connectivity).
Out of scope: interest/personality assessment (survey has no interest data); late help-seeking (process problem);
job listings and placement.

## 7. Literature (prior systems) – Table B1 summary
1. **Al-Dossari et al. (2020)** CareerRec. Saudi IT; no app. KNN, DT, Bagging, Gradient Boosting, XGBoost; 27 self-rated
   skills. 1,707 survey records, 3 classes (Analyst/Developer/Engineer). **58.78% (Gradient Boosting) raw; 70.47% (XGBoost)
   only after duplicating the smallest class** (unclear whether before the split). Limitations: small, self-rated.
2. **Yadalam et al. (2020)** Content-based filtering, cosine similarity, Flask website, engineering students India.
   20,000 rows from unnamed sources, ~50 roles. **No evaluation reported.** Text contradicts itself on collaborative vs content-based.
3. **Siswipraptini et al. (2024)** CPRM, personalised Naïve Bayes, Indonesian CS students, React/Golang web app.
   104 students, 80/20 split (~21 test cases); accuracy 85%, sensitivity/specificity 100%; 91% satisfied (65 surveyed).
   Predicts personality type, not career fit.
Shared weakness: each is a web/desktop system needing a connection, tested only in its own country.

Synthesis (B2 short version): *These systems show that a self-reported profile is enough to produce usable recommendations,
though the evidence behind their reported figures is thin. Deployment goes unexamined in all three: each runs in a browser,
and each was tested only on students from the country where it was built.*

Also noted (not in matrix): Wang et al. (2022) XGBoost + SHAP on 18,000 graduates (Mathematics, MDPI);
Faruque & Khushbu (2025, Education and Information Technologies, Springer) Bangladeshi CS students, six career fields.

### References (APA 7)
- Al-Dossari, H., Abu Nughaymish, F., Al-Qahtani, Z., Alkahlifah, M., & Alqahtani, A. (2020). CareerRec: A machine learning
  approach to career path choice for information technology graduates. *Engineering, Technology & Applied Science Research,
  10*(6), 6589–6596. https://doi.org/10.48084/etasr.3821
- Siswipraptini, P. C., Warnars, H. L. H. S., Ramadhan, A., & Budiharto, W. (2024). Personalized career-path recommendation
  model for information technology students in Indonesia. *IEEE Access, 12*, 49092–49105. https://doi.org/10.1109/ACCESS.2024.3381032
- Yadalam, T. V., Gowda, V. M., Kumar, V. S., Girish, D., & Namratha, M. (2020). Career recommendation systems using content
  based filtering. In *Proceedings of the 5th International Conference on Communication and Electronics Systems (ICCES)*
  (pp. 660–665). IEEE. https://doi.org/10.1109/ICCES48766.2020.9137992
- Interview = personal communication: cite in text only, e.g. (G. [Surname], personal communication, [date]). Not in the list.
- Confirm APA vs IEEE with the lecturer. Use the DOI (not ResearchGate) for Siswipraptini.

## 8. Q&A answers prepared
- *Why these stakeholders?* Careers Office = where students go for this decision; they see it first-hand; no assessment
  tool; agreed to help evaluate. Students = end users. Employers = future stakeholder (job-market alignment).
- *Will you adapt the dataset to Kenya?* Not for training — deliberately. The question is whether global data transfers;
  adapting first would leave nothing to test. We check locally two ways: the 2025 survey's 148 Kenyan respondents (only
  20 fall in the 2025 test set with a usable role, and 32 in the 2024 test set – too few to evaluate on, which is itself
  the argument for Phase 2), and
  Strathmore students + Careers Office judging recommendations. A Kenyan dataset with the same questions is future work.
- *Why train on working developers?* Ten public datasets tested; student datasets were too small (≈200 rows) or had labels
  unrelated to features (classifier at chance) or were deterministic (100% ± 0.000). Stack Overflow was the only large,
  real dataset where a model beat the baseline meaningfully.
