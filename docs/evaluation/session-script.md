# Session script (DRAFT)

> **DRAFT.** The team rewrites this in their own words and tries it in the pilot (2-3 students) before the main sessions.
> Technical steps (participant APK, test code P00, checking rows) are in the main README, "Running a study session";
> this script adds the research side: sampling, timing, what to say, and the debrief.

## Recruitment and sampling
- **Population:** Strathmore computing students in years 3-4. **Target:** 20-30 participants, recruited through the
  Careers Office's channels (Godwin offered to help identify evaluators, interview Q19). **[CHECK]** the route and
  wording with him.
- **Purposive sampling.** Phase 1 shows which families the model predicts worst on held-out survey rows: Game/Graphics,
  DevOps/Cloud and Data/AI have the lowest F1 (`docs/ML_PIPELINE.md` §4 and the per-family figure in `ml/figures/`).
  Phase 2 deliberately includes students whose top match falls in those families, so the evaluation tests the model where
  it is weakest. This is the integration point between the phases (`data-and-analysis-plan.md`).
- A student's top match is only known once they use the app, so sample in two steps:
  1. At sign-up, ask one screening question: "Which of these have you worked with, even in a class project?" with a few
     options per family (for example Unity or Unreal; Docker, Kubernetes or Terraform; pandas or PyTorch; React or Node.js;
     Android or iOS; C or embedded). Invite a spread, with extra invitations to the first three groups.
  2. In each session, record the top match on the code sheet and keep a running count per family.
- **[DECIDE] Quotas,** for example at least 4 participants whose top match is each of Game/Graphics, DevOps/Cloud and
  Data/AI. Keep recruiting until the quotas are met or the last session date passes; report the final counts honestly,
  including any quota not met.
- Also aim for a spread of years of coding: Phase 1 is weakest for 0-2 years, where many students sit.

## Before each session (setup checklist)
- [ ] Participant APK built with the study key and checked with code P00 (main README); P00 rows deleted afterwards.
- [ ] API answers: `https://pathfinder-api-ke.azurewebsites.net/health` shows `"ok": true`. Nobody pushes `ml/` changes
      to `main` on a session day (a deploy restarts the server).
- [ ] Phones charged and online **[DECIDE]** team phones or participants' own; app installed; any earlier study code
      cleared (Saved, Stop sharing) and old runs removed.
- [ ] Printed: information sheets, consent forms, questionnaires (or the online form ready), code cards P01-P30 (one per
      participant, never reused), the code sheet.
- [ ] Roles: a facilitator per participant or pair, and one person who checks rows arrived and keeps the code sheet.
- [ ] Quiet room booked; Wi-Fi tested without a sign-in page (a sign-in page blocks syncing).

## Session (about 30 minutes per participant; add 10-12 if interviewed)
| Time | Step | What the facilitator says or does |
|---|---|---|
| 0:00-0:05 | Welcome, information sheet, consent | "Thanks for coming. This takes about half an hour. Please read this sheet; ask anything. Taking part is your choice and you can stop any time." Collect the signed form. Hand over a code card. Do not write the code on the form. |
| 0:05-0:08 | Join the study **first** | "Open PathFinder, go to Saved, tap Enter study code, type the code on your card and tap Join study." Check the app shows "Study code Pxx". Joining before building the profile matters: anything made before joining is never shared. |
| 0:08-0:15 | Build the profile | "Pick your education level and years of coding, then every skill you have actually used, even in a class project." Do not suggest skills. |
| 0:15-0:22 | Look at the matches | "Have a look at your matches. Open your three closest families and answer Does this match feel right? for each." Stay neutral; don't explain the scores yet. |
| 0:22-0:30 | Questionnaire | "Please copy your three closest families and percentages into part B, then answer the rest." |
| 0:30-0:42 | Interview, if used **[DECIDE]** | `interview-prompts.md`, student prompts. |
| End | Debrief (about 3 minutes) | See below. |

While the participant does the questionnaire, the data person checks their rows arrived (main README, step 4) and
records the top match and status on the code sheet.

## Debrief (say it in your own words)
- The percentages show how closely your skills resemble developers in each family in the Stack Overflow surveys. They are
  not a prediction of success, and a low score is not a judgement of you.
- "In demand in US job ads" comes from US job-posting data (O\*NET); Kenyan demand may differ.
- To talk through your options, book time with the Careers Office.
- Keep your code card. To withdraw or have your records deleted, contact [FILL] with your code before [FILL: date].
- If you used your own phone **[DECIDE]**: you can tap Stop sharing now, or uninstall the study app.

## After each session
- Store signed consent forms [FILL: locked place]; never next to the code sheet.
- Back up questionnaire answers under study codes only.
- Note anything that went wrong (app, wording, timing) for the pilot review.
- After the pilot: rotate the study key (main README) and fix the questionnaire before the main sessions.
