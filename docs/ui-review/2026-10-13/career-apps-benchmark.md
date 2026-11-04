# PathFinder: competitive UX benchmark (career guidance flows)

Research date: 13 Oct 2026. Screenshots live in `research/career/` (filenames below are relative to that folder).
All screenshots are phone-width (about 360-400 px) unless noted as a desktop or marketing image.

## 0. Scope, method and limits

What was examined, and how:

| # | Product | How it was examined | Status |
|---|---|---|---|
| 1 | O*NET Interest Profiler (mynextmove.org now redirects to onetinterestprofiler.org) | Walked the whole public flow in a phone-size browser with mixed neutral answers, no account | Live, best-documented in this report |
| 2 | CareerExplorer by Sokanu | Public pages and career profiles at phone width; test itself sits behind an email/Google sign-up, so the in-test and results screens come from the vendor's own marketing images and a published review | Live |
| 3 | 16Personalities | Answered all 60 questions with neutral answers; stopped at the final page because "See results" submits a form (optional email and gender fields were left empty). Results screens come from the vendor's Play Store screenshots and a user-posted results screenshot | Live |
| 4 | roadmap.sh | Frontend and backend roadmaps, topic drawer, projects tab, at phone width (cookie banner: rejected all) | Live |
| 5 | Truity Career Personality Profiler, CareerFitter | Question pages at phone width; results from Truity's public sample report (PDF) and CareerFitter's own feature images | Live |
| 6 | Fuzu (Kenya), BrighterMonday Kenya | Fuzu Kenya landing and Android app page; BrighterMonday Play listing. Fuzu's assessments sit behind sign-up. BrighterMonday's career-advice URL returned 404 and its "Skills assessments" are an employer screening product | Live, but neither offers a public career test |
| 7 | Coursera career quiz, Google Career Certificates | Public quiz page and certificates page (Google redirects Kenyan visitors to a Sub-Saharan Africa landing page, so the US page was captured through a US scraper) | Live |
| 8 | Android apps on Google Play | Searched Play; examined "Aptitude & Career guidance" (500K+ installs, 4.1 stars, 12.7K reviews) and the 16Personalities app. Dropped "IT Compass: Career Guide" (1+ installs) and "IT Career Roadmap" (listing 404) | See section 8 |
| 9 | Duolingo onboarding | Walked the web onboarding questionnaire (course, source, reason, level, daily goal) at phone width; stopped at the notification-permission primer. Placement and sign-up prompts from a GoodUX teardown | Live |
| + | LinkedIn Career Explorer (added) | linkedin.github.io/career-explorer, public, no login. Added because it is the closest analogue to PathFinder: it matches by skills, not personality | Live |

Limits worth knowing: I did not log in, create accounts, give personal data or accept terms. I did not open O*NET's
"Save or share your profile" dialog (the browser action was blocked by a permission check), so that feature is described
from its label and the "I have a profile" entry point only. Mimo and Sololearn onboarding were not examined.

The one-line takeaway: PathFinder already matches or beats most of these products on offline support, privacy, empty
and error states, run history and per-family feedback. Where the others are clearly ahead is in **explaining the score**
(verbal fit bands, "your profile vs this career" overlays, skill-overlap Venns, sample sizes), **turning a result into a
next step** (tracked learning items, curated free resources, projects by difficulty), **comparison**, and **momentum
during the questionnaire** (instant feedback on each answer).

---

## 1. O*NET Interest Profiler (US Department of Labor)

URLs: https://www.mynextmove.org/explore/ip (redirects), https://onetinterestprofiler.org/

Flow (screens in order):
1. Welcome: three animated "how it works" steps, "Get started" or "I have a profile" (`onet_interest_profiler_welcome_mobile.png`).
2. Instructions: how to answer, "this is not a test", a pre-ticked "Save my progress on this device" toggle with a privacy line (`onet_ip_02_activities_intro_mobile.png`).
3. 30 questions, one per screen, five face buttons, auto-advance on tap, "15 of 30" top right and a progress bar with "16 to go" (`onet_ip_03_question_page_mobile.png`, `onet_ip_04_question15_progress_mobile.png`).
4. Results: RIASEC curve, top three interests as tappable chips, then two next steps: "Choose a Job Zone" or skip ahead to "Careers matching your profile" (`onet_ip_05_results_mobile.png`).
5. Job Zones: pick the level of preparation you have now or plan to have (`onet_ip_07_job_zones_mobile.png`).
6. Matching careers list: fit, job outlook and salary per row, filters and sort (`onet_ip_08_matching_careers_mobile.png`, `onet_ip_11_filters_mobile.png`).
7. Row expands in place: your profile curve overlaid on the career's profile, preparation level, education, typical tasks, a legend for each badge, "Full career report" and "Find jobs" (`onet_ip_09_career_row_expanded_mobile.png`, `onet_ip_10_fit_legend_expanded_mobile.png`).
8. Returning visit: "Welcome back" dialog, continue where you left off or start over (`onet_ip_06_welcome_back_resume_mobile.png`).

Patterns worth stealing:
1. **Fit shown as a word plus an icon, never a bare number.** Each career carries "Best fit", "Good fit" or "Okay fit" with a 1-3 puzzle-piece icon, and the expanded row spells out what the band means. Why it works: users read words faster than percentages and don't over-read a 2-point gap; state is not carried by colour alone. (`onet_ip_08_matching_careers_mobile.png`, `onet_ip_10_fit_legend_expanded_mobile.png`)
2. **"Your profile vs this career" overlay.** A solid line for you and a dashed line for the typical worker, on the same axes, inside the expanded row. Why: it explains the match visually and shows *where* you differ, which is exactly what a student needs to decide whether the gap is worth closing. (`onet_ip_09_career_row_expanded_mobile.png`)
3. **Three facets per row: fit, outlook, pay.** A weather icon for job outlook ("Bright", "Average", "Below average") and dollar signs for salary sit next to fit. Why: it answers Godwin's "does it reflect the job market" concern at a glance without mixing market data into the fit score. (`onet_ip_08_matching_careers_mobile.png`)
4. **Local, opt-out progress saving with a plain privacy line.** "Save my progress on this device" is on by default, with "No personal information, like your name or location, is stored." Why: trust and resumption without an account. (`onet_ip_02_activities_intro_mobile.png`)
5. **Resume dialog on return.** Two clear choices: continue with last profile, or start over. Why: it prevents both lost work and stale results. (`onet_ip_06_welcome_back_resume_mobile.png`)
6. **Filters by fit band, outlook, preparation level and pay.** Why: users can narrow 169 careers to the few that suit their stage; PathFinder's equivalent would be filtering roles inside a family by entry level. (`onet_ip_11_filters_mobile.png`)

---

## 2. CareerExplorer by Sokanu

URLs: https://www.careerexplorer.com/career-test/ , career profile example https://www.careerexplorer.com/careers/software-engineer/ (and its /satisfaction/, /personality/, /job-market/ subpages)

Flow (from public pages, vendor images and a published review):
1. Landing explains the four dimensions of fit and a comparison table against other tests (`careerexplorer_01_landing_mobile.png`, `careerexplorer_landing_sheet.png`).
2. Starting the test requires email or Google sign-in (`careerexplorer_test_entry_login_wall_mobile.png`).
3. Sectioned test: a vertical timeline on the side lists sections (personality archetype ~3 min, career matches ~3 min, degree matches ~1 min, final results ~20 min) and what each unlocks; each item is a 5-point "Hate it" to "Love it" scale with number-key shortcuts and a "Skip question" link (`careerexplorer_review_question.png`). On phones the timeline collapses into a bottom bar: "Up next: Your personality archetype, ~3 mins" with a segmented bar, and a "Save your progress" button top right (`careerexplorer_mkt_01.png`).
4. Mid-test reveals: personality archetype card and trait badges unlock before the test is finished (`careerexplorer_mkt_02.png`, `careerexplorer_mkt_group416.png`).
5. Results dashboard: "Your discoveries" trait badges, "Your top careers" as cards with 5-star match ratings, Share and "View all careers" (`careerexplorer_review_results.png`, `careerexplorer_mkt_phone_assessment.png`).
6. Below the matches: a thumbs up/down "Are you satisfied with your career matches?" and "Your career pathways" cards with programme type, duration, job growth and number of jobs (`careerexplorer_review_career_path.png`).
7. Each career profile has an animated "?% Match" teaser before you test, plus tabs for satisfaction, personality, job market and more (`careerexplorer_03_career_profile_top_mobile.png`).

Patterns worth stealing:
1. **Section timeline with time per section and what each unlocks.** Why: it sets expectations, breaks a long test into wins, and the "Up next" label keeps people moving. PathFinder's 3-stop route already does the first half; the "what you get next" half is missing. (`careerexplorer_review_question.png`, `careerexplorer_mkt_01.png`)
2. **Coarse stars instead of precise percentages.** Matches are rated in half-stars, not "64.2%". Why: avoids false precision on a noisy model. (`careerexplorer_review_results.png`)
3. **Show the sample behind a claim.** The personality tab opens with how many software engineers were surveyed (20,538) before describing them. Why: users can judge how much to trust a description; PathFinder has the same numbers per family in ML_PIPELINE §5 but doesn't show them. (`careerexplorer_06_personality_mobile.png`)
4. **Similar careers in a compact comparison table.** The satisfaction page compares the career with nine neighbours on satisfaction and salary in one table. Why: a cheap, scannable form of side-by-side comparison. (`careerexplorer_05_satisfaction_mobile.png`)
5. **A results-level satisfaction check.** One thumbs question under the whole match list, separate from per-career detail. Why: low-effort signal on the full set; PathFinder only asks per family. (`careerexplorer_review_career_path.png`)
6. **FAQ that answers the uncomfortable questions.** Why results change over time, whether you can retake, whether race or gender are used (they are not), and how data is handled. Why: pre-empts distrust, and "your results may change as you add information" frames re-runs as normal. (`careerexplorer_landing_sheet.png`, right-hand columns)

Anti-pattern to avoid: the email wall before the first question (`careerexplorer_test_entry_login_wall_mobile.png`). Reviews also call the test long (the vendor says ~30 min, a 2026 review says 60-90). PathFinder's "about a minute" is a real advantage; keep it.

---

## 3. 16Personalities

URLs: https://www.16personalities.com/free-personality-test , type page example https://www.16personalities.com/intj-personality , Play: com.neris.sixteenpersonalities

Flow:
1. Test page opens straight into questions under three short promise cards; no sign-up (`16p_01_test_landing_mobile.png`).
2. Six statements per page on a 7-circle agree/disagree scale (bigger circles at the extremes). Answering one dims it, shows a check, and scrolls the next statement into focus (`16p_02_after_first_answer_mobile.png`).
3. A sticky bar with "Previous step" and a progress bar stays at the top from page 2 (`16p_03_page2_progress_mobile.png`, `16p_04_midway_progress_mobile.png`).
4. Last page: optional email ("get results by email and track changes") and optional gender (only used for the avatar), then "See results" (`16p_05_last_page_gender_mobile.png`).
5. Results (from the app's Play screenshots): a card carousel. First the type name and illustration ("Campaigner, ENFP-T"), then one card per trait with a split bar such as 49% Thinking / 51% Feeling and a short explanation, dot pagination and Next (`16p_play_3.jpg`, `16p_results_traits_user_screenshot.jpg`).
6. "Your results" hub with share and retake icons, then a long profile with chapter tabs including Career paths (`16p_play_5.jpg`, `16p_play_6.jpg`, `16p_06_type_profile_top_mobile.png`).
7. Share: a wide illustrated share card per type and social buttons (`16p_social_share_card_intp.png`).

Patterns worth stealing:
1. **Staged reveal, one idea per card.** The result arrives as a short carousel rather than a wall of text. Why: anticipation and comprehension; each card can be read in seconds. PathFinder could reveal "closest match", then "why", then "what's close behind" before landing on the full route list. (`16p_play_3.jpg`, `16p_results_traits_user_screenshot.jpg`)
2. **Honest near-ties.** A 49/51 split is shown as such, with the bar nearly centred. Why: it tells the user the call was close instead of hiding it behind a label. PathFinder can do the same when its top two families are within a few points. (`16p_results_traits_user_screenshot.jpg`)
3. **Auto-advance focus after each answer.** The answered item fades and the next one becomes active. Why: no hunting for the next control on a small screen. (`16p_02_after_first_answer_mobile.png`)
4. **Optional, explained personal fields at the very end.** Email and gender are both optional and each says what it is for. Why: data requests feel fair when they come after value and carry a reason. (`16p_05_last_page_gender_mobile.png`)
5. **A memorable name plus a shareable image card.** Why: an image travels on WhatsApp and Instagram far better than plain text. (`16p_social_share_card_intp.png`, `16p_06_type_profile_top_mobile.png`)

Also noted: a Play review from a non-native English speaker asked for explanations of hard questions; the vendor's answer was "use another language". Kenyan students read English fine, but survey option names (e.g. "Bash/Shell (all shells)", cloud platform brand names) can still be opaque to a first-year.

---

## 4. roadmap.sh

URLs: https://roadmap.sh/frontend , https://roadmap.sh/backend , https://roadmap.sh/frontend/projects

Flow:
1. Role page: title, tabs Roadmap / Projects / AI, bookmark, download, share; "Join 147,368+ tracking this roadmap" (`roadmapsh_01_frontend_top_mobile.png`).
2. The roadmap itself is a large node map with a legend (personal recommendation, alternative option, order not strict) and a link to a beginner-friendly version (`roadmapsh_02_frontend_map_mobile.png`, `roadmapsh_backend_roadmap_mobile.png`). On a phone it is tiny and needs pinch-zoom.
3. Tapping a node opens a full-screen drawer: short description, a highlighted recommended course, "Free resources" tagged Roadmap / Course / Article / Video, a separate "Premium resources" box, an ask-a-question box, and three status buttons Learning (L), Done (D), Skip (S) (`roadmapsh_03_topic_drawer_mobile.png`, `roadmapsh_04_topic_drawer_git_mobile.png`).
4. Projects tab: project ideas filtered Beginner / Intermediate / Advanced, each with a skill tag and "N started" (`roadmapsh_05_projects_by_difficulty_mobile.png`).

Patterns worth stealing:
1. **Per-skill status: Learning / Done / Skip.** Why: it turns "skills to build" from advice into a checklist the user owns, and progress can be shown back. In PathFinder, "Done" could pre-tick that skill the next time the user updates their skills. (`roadmapsh_04_topic_drawer_git_mobile.png`)
2. **Resources typed and split free vs paid.** Every link carries a type badge; paid items are boxed and labelled separately. Why: students on a budget (and a data bundle) can pick an article over a video and never confuse an ad with advice. (`roadmapsh_03_topic_drawer_mobile.png`)
3. **Projects by difficulty with social proof.** Why: "build this" is a more concrete next step than "learn this", and portfolio projects are what Kenyan employers and WBL placements ask for. (`roadmapsh_05_projects_by_difficulty_mobile.png`)
4. **Beginner-friendly version of the same path.** Why: the full map overwhelms juniors; a reduced version respects where they are, which matters given PathFinder's weak 0-2 year band. (`roadmapsh_02_frontend_map_mobile.png`, top-left legend box)
5. **Legend for recommendation strength.** Purple "personal recommendation" vs green "alternative" vs grey "order not strict". Why: tells users which items are core and which are optional. (`roadmapsh_02_frontend_map_mobile.png`)

What PathFinder should *not* copy: the full node map is unreadable on a phone. PathFinder's route-as-list is already the better mobile form.
Existing roadmaps that map onto the six families (all checked live): frontend, backend, full-stack (Web); ai-data-scientist, data-analyst, data-engineer, mlops (Data/AI); devops, aws, docker, linux (DevOps/Cloud); cpp, rust, computer-science (Systems/Embedded, partial fit); android, flutter, react-native (Mobile); game-developer (Game/Graphics).

---

## 5. Truity and CareerFitter

URLs: https://www.truity.com/test/career-personality-profiler-test , sample report https://www.truity.com/sites/default/files/fillpdf/sample_career_personality_profiler_report.pdf , https://www.careerfitter.com/free_test/

Truity flow: instructions box, then a long list of activities each rated on a 5-dot Dislike-Like scale, "Step 1 of 5", Next step; free summary results with a paid full report (`truity_career_test_step1_mobile.png`, `truity_question_list_mobile.png`).
CareerFitter flow: 60 binary questions, one per screen, numbered, with a progress bar that talks ("You are almost done"), eight small trait rings that fill as you answer, and an "Unsure?" tab on the edge that switches to a four-option answer (`careerfitter_feature_adaptive_question.png`); results as a petal chart of work-personality traits (`careerfitter_results_viz_1.png`).

Patterns worth stealing:
1. **Tell people what *not* to worry about.** Truity's instructions say to ignore whether you have the training or what it pays. Why: removes hesitation. PathFinder's equivalent: "Pick anything you've used, even once in a class" (it already says something close; keep it prominent). (`truity_question_list_mobile.png`)
2. **Live partial results while answering.** CareerFitter's trait rings fill after every answer. Why: answering feels productive, not like paperwork. (`careerfitter_feature_adaptive_question.png`)
3. **An escape hatch for uncertainty.** The "Unsure?" tab and Truity's "Neutral". Why: forced choices create guesses; PathFinder's version is letting a student say "I'm just starting" without being blocked by the 3-skill minimum. (`careerfitter_feature_adaptive_question.png`)
4. **Interest tags next to each career.** Truity's report lists the two interest areas that drive each career match next to it, and warns that the first career listed is not automatically the best one for you. Why: short, scannable "why" plus humility. (sample report PDF, no screenshot)
5. **Progress copy that changes near the end.** "You are almost done" replaces a bare percentage. Why: the goal-gradient effect is stronger with words. (`careerfitter_feature_adaptive_question.png`)

Anti-pattern: Truity does not save progress unless you log in first, and email is the only way back to results.

---

## 6. LinkedIn Career Explorer (added)

URL: https://linkedin.github.io/career-explorer/

Flow: a scrolling story explains the method with one worked example (shared skills between two jobs drawn as a Venn, skills nearer the centre are shared, skills nearer a side belong more to that job), then a tool: enter a job and city, get a ranked list of transitions. Each card shows "Match: 94%", a skills-overlap chart with "+4 unique skills to each", "Skills to build", a popularity gauge with a sentence ("may be an untapped opportunity"), and buttons to find jobs and to find people in that role. Ends with a methodology section and a privacy note (`linkedin_ce_venn_story_sheet.png`, `linkedin_ce_transition_card_sheet.png`, `linkedin_ce_02_explore_tool_mobile.png`).

Patterns worth stealing:
1. **Teach the score with one worked example before showing yours.** Why: users understand what "similarity" means before they see a number about themselves. PathFinder could add a one-screen "How matching works" using a fictional student. (`linkedin_ce_venn_story_sheet.png`)
2. **Shared vs unique skills as a picture.** The overlap chart counts skills you share with the target and skills unique to each side. Why: it is the most direct visual for a skills-based recommender like PathFinder. (`linkedin_ce_transition_card_sheet.png`)
3. **"Skills to build" is a short list (about four).** Why: a gap of four feels closable; a gap of twenty does not. PathFinder's "Worth adding" should stay at 3-4 items. (`linkedin_ce_04_skills_to_build_mobile.png`)
4. **"Find people in this role".** Why: for Kenyan students the strongest next step is often a conversation with an alumnus; PathFinder could point to the Careers Office and to Strathmore alumni rather than LinkedIn search. (`linkedin_ce_04_skills_to_build_mobile.png`)
5. **Methodology and privacy threshold in plain view.** It states what data was used, over what period, and that small groups are left out for privacy. Why: credibility. Mirrors PathFinder's "Kenya n = 20, too small" honesty. (bottom of the page, no screenshot)

---

## 7. Coursera career quiz and Google Career Certificates

URLs: https://www.coursera.org/resources/career-quiz , https://grow.google/certificates/ (Kenyan visitors are redirected to https://grow.google/intl/ssa-en/)

Coursera flow: 20 questions in four labelled sections (work style, skills, knowledge, values) on one page, "See your career path", results as bars per domain (green = strong match, orange = developing), then career cards (`coursera_career_quiz_mobile.png`).
Google flow: certificate cards, each with rating, one-line description, an "If you like: ..." line and a start link; headline stats on salary and job postings; localised regional landing page for Africa (`googlecert_landing_us_mobile.png`, `googlegrow_ssa_redirect_landing_mobile.png`).

Patterns worth stealing:
1. **Career cards with the same five slots every time.** Coursera: what it is, key skills, daily work, growth path (for example Senior Developer, then Tech Lead, then CTO), recommended learning. Why: consistent slots make families comparable without a compare screen. (`coursera_career_quiz_mobile.png`)
2. **"If you like ..." hook per career.** Google adds one line of activities you'd enjoy. Why: it connects a skills result to interests without asking interest questions (PathFinder can't add inputs the model lacks, but static copy is fine). (`googlecert_landing_us_mobile.png`)
3. **Two-colour bars that separate "strong" from "developing".** Why: reframes a weak match as "developing", which is kinder and more accurate for students. (`coursera_career_quiz_mobile.png`)
4. **Regional localisation.** Google routes Kenyan visitors to an Africa page that features Digital Skills for Africa. Why: local programmes are more actionable than US ones. (`googlegrow_ssa_redirect_landing_mobile.png`)

---

## 8. Android apps on Google Play

"Aptitude & Career guidance" (testvocacional.app, com.softF.Vocacional; 500K+ installs, 4.1 stars, 12.7K reviews), plus the 16Personalities app (100K+, 4.0).

Flow (from Play screenshots `aptitudecareer_play_1.jpg` through `aptitudecareer_play_6.jpg`): a home with three tests as cards, each with a start button; a "Vocational map complete" summary (top areas, interests, strengths, key traits); a per-career page built as a list of questions (What is it? What subjects are studied? What are the hardest subjects? What is the job market like? Why study this?); a "Compare the careers you are interested in" feature; short videos from professionals; a chat assistant that greets you after a test.

Patterns worth stealing:
1. **Career detail as plain questions.** Why: students arrive with exactly these questions; question-shaped rows are easy to scan and to answer offline from static content. (`aptitudecareer_play_4.jpg`)
2. **A one-screen integrated summary.** Why: after several steps the user gets a single "here is your map" page that is easy to screenshot and take to an adviser. (`aptitudecareer_play_3.jpg`)
3. **Compare careers the user has shortlisted.** Why: decision support, not just ranking. (`aptitudecareer_play_4.jpg`, headline)
4. **"Hardest subjects" and "what you'll study".** A review singles this out as the most useful part. Why: it sets realistic expectations. PathFinder's version: "Hardest part for most students" per family (static). (`aptitudecareer_play_4.jpg`)

Watch-outs from reviews: paywalls after the free test produced the angriest reviews; one 4-star review asked for clearer question wording. PathFinder is free; keep every result screen free and readable.

---

## 9. Duolingo onboarding (questionnaire part)

URL: https://www.duolingo.com/register then /welcome steps; teardown https://goodux.appcues.com/blog/duolingo-user-onboarding

Flow: choose course (each option shows its learner count) (`duolingo_01_choose_course_mobile.png`) -> mascot greeting, progress bar already at 10% (`duolingo_03_q1_mobile.png`) -> how did you hear (`duolingo_04_q2_mobile.png`) -> why are you learning (`duolingo_06_q3_mobile.png`) -> how much do you know, as five can-do statements with signal-bar icons (`duolingo_07_q4_mobile.png`) -> what you can achieve (`duolingo_08_q5_mobile.png`) -> daily goal; picking one changes the mascot's speech bubble to the consequence ("That's 50 words in your first week") (`duolingo_10_q6_selected_mobile.png`) -> notification primer (`duolingo_11_q7_mobile.png`) -> start from scratch or take a placement test (`duolingo_goodux_level_selfsegment.png`, `duolingo_goodux_placement_test.png`) -> first lesson -> sign-up prompt only after value (`duolingo_goodux_signup_prompt.gif`).

Patterns worth stealing:
1. **Instant consequence feedback on each answer.** The speech bubble restates what your choice means. Why: every tap is rewarded and the user learns why the question matters. PathFinder can do this on the years stepper and skill picks with static text. (`duolingo_10_q6_selected_mobile.png`)
2. **Endowed progress.** The bar starts partly filled. Why: people are more likely to finish something already begun. PathFinder's route could show stop 1 as "reached" on the Welcome CTA. (`duolingo_03_q1_mobile.png`)
3. **Can-do level options with an icon scale.** Why: self-rating is easier with concrete statements than with numbers. (Caution: PathFinder's model has no proficiency column, so don't add this as a model input; it could still shape *copy*, e.g. which "Worth adding" items to show.) (`duolingo_07_q4_mobile.png`)
4. **"New here?" vs "Already know some?" fork.** Why: beginners and experienced users get different paths without a long quiz. PathFinder's version is a gentle beginner path for 0-1 years. (`duolingo_goodux_level_selfsegment.png`)
5. **Social proof on options.** Learner counts beside each course. Why: reassurance. PathFinder could show "1,391 mobile developers in the survey" beside each family. (`duolingo_01_choose_course_mobile.png`)
6. **No account before value.** Why: PathFinder already does this; keep it.

---

## 10. Fuzu and BrighterMonday (Kenya)

URLs: https://www.fuzu.com/kenya , https://www.fuzu.com/fuzu-app , Play: com.brightermonday

Fuzu is a jobs and learning platform ("job matches, learning pathways and career advice"), 590 open jobs in Kenya on the day captured, and an "Information technology, software development, data" category (`fuzu_kenya_landing_mobile.png`). Its Android app advertises an offline mode where content is downloaded on Wi-Fi to read later, and low data use (`fuzu_app_offline_experience.png`, `fuzu_app_low_data.png`, `fuzu_app_home_screen.png`). Assessments and pathways sit behind sign-up, so they were not examined.
BrighterMonday Jobs (4.6 stars, 5.7K reviews) is a job board app with saved jobs and alerts (`brightermonday_play_1.jpg` through `brightermonday_play_4.jpg`). One review complains that the profile is stuck at 97% with no hint of what is missing, a reminder to always say what is incomplete.

Patterns worth stealing:
1. **Offline as a headline feature, with explicit "download on Wi-Fi".** Why: Kenyan users pay per bundle (around KSh 250 per GB for a monthly Safaricom bundle, per Business Daily Africa) and value apps that say how they save data. PathFinder is already offline-first; say so in the same plain terms and add a Wi-Fi-only option for anything heavy. (`fuzu_app_offline_experience.png`, `fuzu_app_low_data.png`)
2. **Local job categories and counts.** Why: a family-level link to live Kenyan listings (Fuzu or BrighterMonday search) would answer Godwin's job-market request without PathFinder inventing demand numbers. Note: job listings are out of scope in PROJECT_CONTEXT §6, so treat this as an optional outbound link, and decide as a team. (`fuzu_kenya_landing_mobile.png`)
3. **Explain what's missing.** From the BrighterMonday review: if anything is "incomplete", name it. Applies to PathFinder's skill minimum and to "Update my skills".

Other local resources found but not examined in depth: Ajira Digital (government digital-skills programme), Generation Kenya (6-week programmes), Kenya Skills hub (posttraining.go.ke), Google Digital Skills for Africa, and two Kenyan school-leaver course matchers (Orbit Careers, DiraPath). These are good targets for "Worth adding" links.

---

## 11. Cross-product pattern table

PathFinder column answered from the brief and DESIGN_SPEC only. Effort is a guess for the team in XML views + Room.

| # | Pattern | Who does it | PathFinder already? | Value | Effort |
|---|---|---|---|---|---|
| 1 | Verbal fit band + icon beside (or instead of) the % | O*NET, CareerExplorer (stars), Coursera (green/orange) | No (exact % only) | High | S |
| 2 | Flag near-ties between top matches | 16Personalities (49/51) | No | High | S |
| 3 | Confidence caveat tied to the user's situation (e.g. low experience) | (none do it well; LinkedIn methodology, Truity caveat closest) | Partly (general note box) | High | S |
| 4 | "You vs typical person in this career" overlay | O*NET overlay, LinkedIn Venn | Partly ("You already have" / "Worth adding" chips) | High | M |
| 5 | Show sample size behind each family | CareerExplorer (20,538 surveyed), Duolingo learner counts | Partly (24,127 total on Matching screen) | Med | S |
| 6 | Per-skill Learning / Done / Skip tracking | roadmap.sh | No | High | M |
| 7 | Curated resources, typed (video/article/course), free vs paid split | roadmap.sh, Coursera, Google | No (skills to build has a short "why" only) | High | S-M |
| 8 | Project ideas by difficulty | roadmap.sh | No | Med | S (static) |
| 9 | Beginner-friendly version of the path | roadmap.sh, Duolingo (start from scratch) | No | Med | S |
| 10 | Side-by-side comparison of two careers | CareerExplorer table, Aptitude app, LinkedIn pairs | No | High | M |
| 11 | Consistent card slots (daily work, growth path, "if you like") | Coursera, Google, Aptitude app | Partly (roles, why it fits, skills to build) | Med | S (content) |
| 12 | Instant feedback on each answer | Duolingo bubble, CareerFitter rings | Partly (live hint counts skills) | Med | S-M |
| 13 | Endowed progress / "up next" with time | Duolingo, CareerExplorer | Partly (3-stop route, "about a minute") | Low | S |
| 14 | Per-section completion marks | CareerExplorer timeline, Truity steps | Partly ("n picked" per tab) | Low | S |
| 15 | Escape hatch for unsure / beginners | CareerFitter "Unsure?", Truity neutral, Duolingo fork | No (hard minimum of 3 skills) | Med | S |
| 16 | Plain-language help for jargon options | 16P review request; O*NET help button | No | Med | S |
| 17 | Staged results reveal | 16Personalities carousel, CareerExplorer unlocks | Yes (Matching steps, trunk-grow reveal) | Low | - |
| 18 | Resume dialog: continue or start over | O*NET | Partly (returning users land on Matches; profile kept on error) | Med | S |
| 19 | Save progress locally, no account, privacy line | O*NET, Duolingo | Yes | - | - |
| 20 | Retake and see how results moved | CareerExplorer (retake, results update), 16P retake icon | Yes (timeline + change sentence) | - | - |
| 21 | Shareable image card or PDF | 16Personalities, Aptitude app (PDF), Truity (paid PDF) | Partly (plain-text share summary) | Med | M |
| 22 | Results-level "are these right?" check | CareerExplorer thumbs | Partly (per-family feedback only) | Low | S |
| 23 | Methodology / FAQ that answers "why did it change", "what isn't used" | CareerExplorer FAQ, LinkedIn methodology | Partly (note box) | High | S |
| 24 | Job outlook / market facet kept separate from fit | O*NET, CareerExplorer, Google, Coursera | No | Med | S if link-out, L if data |
| 25 | Talk to a person in the role | LinkedIn "find connections" | Partly (Talk it through with Careers Office) | Med | S |
| 26 | Offline and low-data stated as features; Wi-Fi-only for heavy content | Fuzu | Partly (offline banner, offline results) | Med | S |
| 27 | Local learning programmes as next steps | Google SSA page; Fuzu pathways | No | High | S (static) |
| 28 | Filters inside a long result list | O*NET | N/A (only six families) | Low | - |
| 29 | Email or login before the test | CareerExplorer, Truity (to save) | No, correctly | (avoid) | - |

---

## 12. Theme notes

### (a) Questionnaire progress and momentum
- Best in class: Duolingo (bar starts at about 10%, a speech bubble reacts to each choice, one question per screen), O*NET ("15 of 30" plus "16 to go", auto-advance), CareerFitter ("You are almost done" in the bar, live trait rings), CareerExplorer (section timeline with minutes and what each section unlocks).
- PathFinder today: 3-stop route, "Step n of 3", "n picked" per tab, live hint ("Pick 2 more to continue"), Continue disabled until valid. Good.
- Gaps: no reaction to *what* was picked. Suggested: a one-line live note under the picks tray driven by the per-family lift table already in the model bundle, e.g. "Kotlin and Firebase are common among mobile developers." It must not reveal a score; it only names families where the picked skills are common. For the years stepper, a line that names the band: "That puts you with developers in their first two years." Also mark a Skills tab as visited/complete with a check, not colour alone.

### (b) Results reveal
- Best: 16Personalities' carousel (type, then each trait with its split and meaning), CareerExplorer's early unlocks, O*NET's two-path next step (narrow by preparation, or see all).
- PathFinder today: Matching screen with three steps, skeleton, then the trunk-grow route reveal. Already strong.
- Gaps: the "why" is a single sentence on the top card. Add the comparison visual (theme c) inside the expanded row, and handle near-ties explicitly on the top card ("Data and AI is only 3 points ahead of Web development. Look at both.").

### (c) Communicating match scores honestly
- O*NET avoids numbers entirely (Best/Good/Okay fit with a legend). CareerExplorer uses half-stars. Coursera uses green "strong match" vs orange "developing". 16P shows close splits. LinkedIn shows a % but explains the metric first with a worked example.
- PathFinder has unusually good evidence to do this well: ML_PIPELINE §4b says top scores of 80% and above were right about 91-95% of the time, 60-80% about 74%, 40-60% about 62%, and under 40% about 51%. Use these to pick wording bands (for example "Strong resemblance" at 80+, "Clear resemblance" 60-80, "Partial resemblance" 40-60, "Weak resemblance" under 40), keep the % as secondary text, and keep "resemblance, not odds" framing.
- Add a situational caveat: when years coding is 0-2, show a short note that PathFinder is least sure for people early in their coding (the 0-2 band is only 2.6 points above its own baseline). This is non-negotiable #6 made visible, not hidden in a report.

### (d) Comparing two careers side by side
- CareerExplorer: a table of similar careers with satisfaction and salary. Aptitude app: a compare feature for shortlisted careers. LinkedIn: pairwise overlap with "+n unique skills to each". O*NET: your profile vs one career.
- PathFinder has nothing here. Suggested: from Matches (long-press or a "Compare" action) or from Saved, pick two families and show two columns: match band, skills you have for each, worth-adding for each, skills that count for both, common roles. In route-map language: two lines leaving "You", with shared skills as a shared stretch of track. All of it is offline (static content plus the stored run).

### (e) What to learn next and learning resources
- roadmap.sh is the model: description, typed free resources, paid items separated, Learning/Done/Skip with keyboard shortcuts, projects by difficulty, a beginner version. Coursera adds daily work and a growth ladder. LinkedIn keeps "skills to build" to about four. CareerExplorer adds training programmes with duration and type.
- PathFinder today: "Worth adding" chips and "Skills to build next" rows with a short why.
- Suggested: each skill-to-build row gets (1) one free resource link with a type badge and a data hint ("Article", "Video, needs data"), (2) a link to the matching roadmap.sh roadmap for the family, (3) Learning / Done / Skip saved in Room, and (4) one beginner project. Ticked "Done" skills pre-select in "Update my skills". Prefer Kenyan and free options where they exist (Ajira Digital, Google Digital Skills for Africa, Generation Kenya).

### (f) Saving, history and re-taking
- O*NET saves on-device by default and asks "continue or start over" on return. CareerExplorer says you can pick up anywhere and that results update as you add information. 16P offers optional email to track changes and a retake icon. Truity only saves with an account (avoid).
- PathFinder today: saved families, run history timeline with a change sentence, "Update my skills". This is ahead of every product examined except CareerExplorer.
- Gaps: a resume choice when an unfinished profile exists; a "what if I add this skill?" re-run from a Worth adding chip (online only) to make history feel purposeful.

### (g) Sharing results
- 16Personalities: an illustrated share card per type plus social buttons. CareerExplorer: one-click share of archetype and matches. Aptitude app and Truity: PDF report. O*NET: save or share a profile (code-based, not explored).
- PathFinder today: plain-text summary via the share sheet for the Careers Office.
- Suggested: add an image option (a route-map card with the top three families, the bands and the date) for WhatsApp, and keep the text version for advisers. Keep it offline (render on device).

### (h) Trust, privacy and limitations
- Best: O*NET's one-line privacy promise next to the save toggle; CareerExplorer's FAQ (why results change, retakes, no race or gender used, data handling); LinkedIn's methodology and privacy threshold; Truity's "the first career listed isn't necessarily best"; Coursera's "a starting point, not a destination"; IT Compass's "does not replace professional counselling".
- PathFinder today: "Your answers stay on this phone", the note box about the Careers Office, the demo-model notice.
- Suggested: a "How PathFinder works" sheet reachable from Matches: data source (Stack Overflow 2025 survey, number of developers per family), what is not used (age, gender, country), why results can change between runs, the experience-band limitation, and that scores are resemblance not chances of success.

### (i) Empty, loading and error states
- O*NET: welcome-back dialog. Fuzu: offline content. CareerExplorer: none visible. 16P: none visible.
- PathFinder already has empty states (Matches, Saved), a skeleton loading state, a clear connection error with "Try again" and "Open earlier results", and an offline banner. This is better than every product examined. Small additions: show the date of the results being viewed when offline ("Results from 10 Oct"), and say exactly why a button is disabled (BrighterMonday review lesson).

### (j) Kenya and Africa specifics
- Data cost: around KSh 250 for a monthly 1 GB Safaricom bundle (Business Daily Africa); hourly bundles are cheaper but short. Fuzu markets offline reading and low data use. PathFinder should label outbound links that need data, avoid autoplay video, and keep any model call to one small request.
- Localisation: Google sends Kenyan visitors to a Sub-Saharan Africa page with Digital Skills for Africa; nothing else examined adapts to Kenya. Local next steps (Ajira Digital, Generation Kenya, Kenya Skills hub, Strathmore Careers Office and alumni) would be unique to PathFinder.
- Local job market: Fuzu and BrighterMonday have live IT listings. A link-out per family would respond to Godwin's request honestly, but job listings are out of scope in PROJECT_CONTEXT §6, so this is a team decision. Never show an invented demand figure.
- Devices: mid-range Android; no product examined offers a "lite" mode, but Fuzu's PWA-style install and low-data claims show the expectation.

---

## 13. Ranked top 12 improvements for PathFinder

Ordered by value to the evaluation (Phase 2 students judging accuracy) and to Godwin, then by effort.

1. **Fit bands with calibrated wording, near-tie and low-experience caveats (Matches and Career family).** Replace the lead number with a resemblance band from the §4b calibration, keep % as secondary, add "close call" copy when the top two are within a few points, and show the 0-2 year caveat. From O*NET, 16Personalities, Coursera. Effort S. Directly improves perceived accuracy and keeps non-negotiable #6 visible.
2. **"Your skills vs developers in this family" view in the expanded row and detail page.** For the family's most telling skills, show what share of that family's survey developers use each one and mark which you have. Precompute per-family prevalence in `train.py` and ship it as an asset, so it works offline and adds no model input. From O*NET overlay and LinkedIn overlap. Effort M.
3. **Learning / Done / Skip on "Skills to build next", stored in Room, feeding "Update my skills".** From roadmap.sh. Effort M. Turns a result into a plan and gives returning users a reason to come back.
4. **Curated, typed, free-first resources per skill and a roadmap.sh link per family, with data hints.** Prefer Kenyan and free programmes. From roadmap.sh, Coursera, Google SSA. Effort S-M (mostly content in `careers.json`).
5. **"How PathFinder works" sheet.** Data source and per-family sample sizes, what isn't used, why results change, the experience limitation, resemblance not odds. From CareerExplorer FAQ and LinkedIn methodology. Effort S. Strong for the report and for Godwin.
6. **Compare two families.** Two-column view reachable from Matches and Saved, drawn as two routes from "You" with a shared stretch for shared skills. From CareerExplorer, Aptitude app, LinkedIn. Effort M.
7. **Live, score-free feedback during About you and Skills.** One line reacting to the years value and to picks ("common among mobile developers"), using the lift table. From Duolingo and CareerFitter. Effort S-M.
8. **Richer, consistent family content.** Same slots for every family: what the work is day to day, an entry-level role for students, a growth path, "if you like ..." line, hardest part for most students, one beginner project. From Coursera, Google, Aptitude app, roadmap.sh projects. Effort S (content only, no new inputs).
9. **Beginner path for 0-1 years.** Let students with fewer than three skills continue with a clear "early signal" framing and a beginner roadmap link rather than a hard block. From Duolingo's fork, CareerFitter's "Unsure?", roadmap.sh beginner versions. Effort S. Check with the ML side that 1-2 skill profiles still produce sensible scores before shipping.
10. **Shareable image card alongside the text summary.** Rendered on device, with date and bands, good for WhatsApp and for the Careers Office. From 16Personalities and the Aptitude app's PDF. Effort M.
11. **Resume and "what changed" polish.** A continue-or-start-over choice when an unfinished profile exists, the results date shown when offline, and "why is this disabled" text on every disabled button. From O*NET and the BrighterMonday review. Effort S.
12. **Local next steps and an optional job-market link-out.** Link each family to Kenyan training programmes and the Careers Office, and (if the team agrees it fits scope) to a live Fuzu or BrighterMonday search for that family, labelled as needing data. From Fuzu, Google SSA, O*NET's separate outlook facet. Effort S. Answers Godwin's market question without inventing local numbers.

Not recommended: personality or interest questions (no model column, non-negotiable #3), proficiency sliders per skill (same reason), an email or account step, a full roadmap.sh-style node map on a phone, paywalled detail.
