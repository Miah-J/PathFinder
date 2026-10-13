# Phase 2 evaluation kit (DRAFT)

> **DRAFT for the PathFinder team.** Every file in this folder is a starting point prepared with AI assistance. Khillon and
> the team rewrite it in their own words, check it with the ethics reviewer and the lecturer, and declare the AI help as
> the Week 5 guidance requires (ICS 3202 class conduct clause 6). Nothing here is ready to hand to a participant or to
> submit as it stands. Items marked **[DECIDE]** are the team's choices; items marked **[CHECK]** must be verified.

Phase 2 asks Strathmore computing students (years 3-4) and the Careers Office to judge PathFinder's recommendations
(`docs/PROJECT_CONTEXT.md` §4). It runs before 16 Nov, after a pilot with 2-3 students.

| File | What it is |
|---|---|
| `questionnaire.md` | Likert items on how accurate the top three families feel, usefulness, ease of use, "Is this career available in Kenya?", and free text |
| `interview-prompts.md` | Short semi-structured prompts for students and for the Careers Office review, laid out so either method choice works |
| `consent-form.md` | Participant information sheet and consent form: what is collected, where it goes, how to withdraw, Data Protection Act 2019 |
| `session-script.md` | Recruitment and purposive sampling, setup checklist, minute-by-minute session, debrief |
| `code-sheet.csv` | One row per participant: study code, sampling, app results, questionnaire answers, status |
| `qual-codebook.csv` | Codebook template for the open answers and interviews, with a few starting codes |
| `data-and-analysis-plan.md` | Where each piece of data lives, how it is exported and cleaned, and how Phase 1 links to Phase 2 |

## Decisions the team must make
- **[DECIDE] Mixed methods or Likert only.** The ROADMAP lists this as open. Option A: questionnaire with open-text items
  only; it is then a quantitative descriptive evaluation and the "mixed methods" label should go. Option B: add short
  interviews with a purposive subsample (explanatory sequential, QUAN -> qual). The questionnaire and prompts work for both.
  Whichever you choose, use the same wording in the proposal, the slides and the report.
- **[DECIDE] Paper or online questionnaire.** An online form tool is another place the data goes; the consent form must
  then name it and say where it stores data.
- **[DECIDE] Participants' own phones or team phones.** Own phones need the participant APK sideloaded; team phones avoid
  installing anything on a student's device.
- **[DECIDE] Interview record:** written notes only, or audio. Audio adds storage and deletion duties and a consent item.
- **[DECIDE] Sampling quotas** for the weak families (see `session-script.md`).
- **[DECIDE] Retention date** after which all study data is deleted, and the last date a participant can withdraw.
- **[DECIDE] Whether names and codes are ever linked** (see `consent-form.md`, "Keeping names apart from codes").
- **[DECIDE] Ease-of-use measure:** the single item in the questionnaire, or the 10-item System Usability Scale.

## Checks before any session
- **[CHECK] Ethics approval** in place, and its reference number written into the consent form (Khillon).
- **[CHECK] Data Protection Act 2019** wording with the ethics reviewer: consent and withdrawal (s.30, s.32), rights
  (s.26), erasure (s.40), and transfer outside Kenya (s.48-49), because the database is in South Africa.
- **[CHECK]** Whether the reviewer also expects a NACOSTI research licence for this study.
- **[CHECK]** The consent wording matches what the app shows (`app/src/main/res/values/strings.xml`: the Welcome note and
  the "Join the study" dialog). The Welcome note says answers "aren't stored"; that holds only for students without a
  study code, so the information sheet must explain the difference.
- **[CHECK]** Recruitment through the Careers Office is agreed with Godwin, through the proper channels (interview Q19).
- **[CHECK]** The participant APK is built and tested as in the main README, "Running a study session".

## What not to write
- No figures about the Careers Office (how many students ask, how often) unless Godwin gives them and agrees to their use.
  The interview found there are no records (Q7, Q9).
- No claim that a recommendation predicts success, or that PathFinder causes anything. Scores show how closely a
  student's skills resemble developers in each family.
- No claim beyond Strathmore computing students.
