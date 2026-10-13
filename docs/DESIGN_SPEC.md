# Draft 3 "route map" – UI/UX specification

Source of truth for the look: `docs/design-reference/Route*.dc.html` (the final, polished Draft 3 artboards from the
Claude design canvas). Those files use a canvas runtime (`support.js`, `<x-dc>`, `{{bindings}}`) that is not included –
read them for exact markup, spacing, copy and behaviour, don't try to open them in a browser.

## Concept
Careers as **routes on a transit map**. The user is the origin stop ("You"); career families are stops on a line, sized
by match strength. The motif repeats on Welcome (hero map), Matches (vertical route list), Career family (roles as stops)
and Saved (run history as a timeline). It is the one bold element; everything else stays quiet.

Built with: ui-ux-pro-max (palette + type pairing + mobile pre-delivery checklist), frontend-design (avoid generic AI
tells: no monospace labels, no all-caps eyebrows, no "·"-joined meta, no "→" in buttons, sentence case), taste-skill
redesign audit (orphans, tabular numbers, tinted shadows, empty/loading/error states), GSAP motion rules (one orchestrated
reveal per screen, feedback motion on interaction, everything off under reduced motion).

## Tokens
| Token | Hex | Use |
|---|---|---|
| ink | #0C4A6E | headings, body ink, offline banner bg |
| primary | #0369A1 | buttons, active states, top-match card, route line |
| primary-deep | #0B5E8E | buttons on primary backgrounds |
| bg | #F0F9FF | screen background |
| surface | #FFFFFF | cards, inputs |
| muted | #475569 | secondary text (≥ 7:1 on bg) |
| line | #BAE6FD | borders on interactive surfaces, light route |
| soft | #E0F2FE | selected rows, chips tray, note boxes, segmented control |
| mid | #7DB9DB | weak stops, dashed "to learn" borders |
| wait | #CBD5E1 | pending step outline |
| green / green-bg / green-ink | #15803D / #DCFCE7 / #14532D | "you have this skill", completed steps |
| disabled / disabled-ink | #E2EAF0 / #64748B | disabled buttons |
Palette source: ui-ux-pro-max colour DB, "Job Board/Recruitment" (verified match).
Rule: outlines only on things you can tap or type in; content cards use a soft blue-tinted shadow
(`0 1px 2px rgba(12,74,110,.06), 0 6px 16px -6px rgba(12,74,110,.12)`; Android: 3dp elevation with ink-tinted shadow).

### Role tokens (Android) and dark theme
Some colours above do two jobs (white is both the card fill and the text on blue). The app splits them into roles so
dark mode can change one without the other. In light mode each role equals the colour it replaced.
| Role token | Light | Dark | Use |
|---|---|---|---|
| bg / surface / soft / line | as above | #081620 / #132B3D / #183A52 / #27475F | screen, cards, selected/tray boxes, borders |
| ink / muted | as above | #E2F1FB / #A3B6C4 | text |
| primary / primary-deep | as above | #0B6FAB / #0A5C8F | **fills only** (buttons, top-match card, hero) |
| accent | #0369A1 | #6CC6F2 | text, icons, route lines and stop rings on screen or cards |
| on-primary / -muted / -soft | #FFFFFF / #F0F9FF / #E0F2FE | same | text and icons on primary fills |
| banner | #0C4A6E | #15405E | offline banner |
| route-light / grid | #BAE6FD / #EEF6FC | #2E5D7C / #1A3447 | empty-state dotted route, Welcome ghost lines |
| green / green-bg / green-ink / green-icon | as above, icon #15803D | #1C8A47 / #103224 / #9BEDBB / #5ADB8E | skill chips, done steps |
Dark mode follows the system setting (`values-night`). Every text pair meets WCAG AA (body text 7:1 or better).
Cards separate by a lighter surface plus a 1dp line instead of shadow. The launcher icon keeps its light tile in
both modes; the Android 12+ splash disc follows the theme.

## Type
- Headings: **Space Grotesk** Bold (display/titles) and Medium (section titles). Body: **DM Sans** v4 (opsz 14)
  Regular/Medium/SemiBold; SemiBold (600) wherever the reference uses 600. No DM Sans Bold.
- Scale: hero 36 / display 30 / title 20 / number 18–40 / body 16 / small 14 / caption 13. Min 13sp.
- Tight tracking on big headings (−0.03em), normal on body. Tabular figures for all percentages.
- Headings balanced (no orphan last word), sentence case everywhere.

## Shape, spacing, touch
- Radii: buttons 16, panels 20, rows 16, segmented 14/11, chips pill, hero card 28.
- Gutter 24; section rhythm 16/24/28/32; 4/8 spacing grid.
- Touch targets ≥ 48dp (44px on web canvas). Icon buttons always have content descriptions.

## Motion
- Welcome: once the splash has gone, the six routes draw out from "You" one after another (600 ms each, 120 ms apart),
  each stop pops and its label fades in as its line arrives; the steps rise, and the button and note are in by 900 ms.
  Plays once per launch; any touch finishes it at once.
- Matches: once per run, matching hands over to the results (motion reference, scene 1): a confirm haptic, the loading
  header leaves (200 ms, up 16dp) while the skeleton route slides up into place (500 ms, FLIP), "Your matches" arrives
  150 ms later, then the trunk grows from "You" (900 ms). Each stop pops as the line reaches it, its skeleton fades
  (100 ms) and its row arrives (300 ms, 8dp from the right) as its % counts up. The bottom navigation arrives after the
  third family, the note last. Coming back to Matches shows the route drawn.
- Feedback motion: chip/save pop (overshoot, ~0.25s), years number ticks up/down, expanding rows reveal contents.
- Screen transitions: forward = slide in from right; back = reverse; top-level tabs = fade.
- **All of it disabled when the system "remove animations" setting is on.**

## Navigation
Onboarding stack: Welcome → About you (step 1/3) → Skills (2/3) → Matches, whose first state is matching (3/3).
"Find my matches" opens Matches with `run = true` and clears the stack, so Matches is never on it twice. Cancelling or
backing out of a first run that fails returns to Skills with the picks intact and About underneath.
Bottom navigation (on Matches, Saved and Profile): **Matches · Saved · Profile**. Back from Saved or Profile goes to
Matches. Profile's "Change" buttons open About you or Skills in editing mode: the button reads "Done" and goes back.
A new run on changed answers starts the same way as the first: Profile's "Update my matches" and the Matches banner open
Matches with `run = true`, and Saved's "Update my skills" leads to Skills, whose "Find my matches" does. Each clears the
stack, so back from the refreshed results leaves the app and never lands on an earlier screen.
Returning users (a run exists in Room) skip Welcome and land on Matches.

## Screens
### 1. Welcome
Logo + "PathFinder". Map card (surface, radius 28, 1dp line): six equal routes from "You", one to each career family,
none emphasised because nothing is known about the user yet. The family names are a text column on the right
(alphabetical: Data & AI, DevOps & cloud, Game & graphics, Mobile development, Systems & embedded, Web development);
each route leaves a shared trunk, bends 45 degrees and ends at a stop beside its label's centre, so the lines follow
the text at any size and never cross a label. Two faint ghost lines (grid colour) run in from the card's top and
bottom edges, clear of the routes. TalkBack reads the card once ("Six routes leading from you, one to each tech career
family: ..."). Headline "Where could your skills take you?"; body "Tell PathFinder what you've worked with. It compares
you with working developers and maps the tech careers you're closest to."
"How it works" strip: 1 Your background · 2 Your skills · 3 Your routes (numbered stops on a line; stacked at 150% text).
CTA "Build my profile"; note "Takes about a minute. Your answers are sent securely to work out your matches and aren't
stored." (the profile goes to the model API over HTTPS, is used for the match and is discarded).

### 2. About you (Step 1 of 3)
Header: back button, route-style progress (3 stops), "Step 1 of 3", title "Start with where you are now".
Education radio list in a bordered panel (Secondary school · At university, no degree yet · Diploma or associate degree ·
Bachelor's degree · Master's degree or higher · Something else) – selected row tinted soft with filled check.
Years spent coding: big number + unit, − / + buttons, quick picks 0 · 1 · 2 · 3 · 5 · 10+; help "Include school,
bootcamps and teaching yourself. Starting out? Zero is fine." Footer: hint "Choose your education level to continue"
until chosen; "Continue" disabled until then.

### 3. Skills (Step 2 of 3)
Title "What have you worked with?", body "Pick anything you've actually used, even in a class project."
Search field (searches all categories by name, short label or alias, e.g. "js", "postgres", "k8s"). Segmented tabs
Languages · Databases · Tools · Frameworks with "n picked". Tools holds platforms, build and package tools and game engines;
Frameworks holds web frameworks and libraries (e.g. Pandas, React Native). Options come from the generated
`assets/skill_catalog.json`, most used first. Each tab opens at its 20 most used options plus anything already picked, then
a text button "Show all 55 languages" (databases, tools, frameworks) reveals the rest in place and becomes "Show fewer
languages"; above it a status line "Showing all 55 languages" appears (polite live region, so TalkBack hears the change
while its focus stays on the toggle). A search shows its first 20 matches with "Show all N matches" / "Show fewer
matches" the same way. Expanding only adds chips and collapsing only removes the ones past the cut. Pill chips toggle (selected = primary fill + check, pop on tap).
No results: "No match for “x”" + advice + "Clear search". Footer: horizontal "Your picks" tray of removable chips, live hint ("Pick 2 more to continue" /
"5 skills picked. Add more for a sharper match."), "Find my matches" enabled at ≥ 3 skills. Chips, the picks tray and
every other place a skill is shown use the catalog's short label when it has one ("Bash/Shell", "AWS", "SQL Server");
the profile, Room and the API keep the exact survey wording ("Bash/Shell (all shells)").

### 4. Matching (the loading state of Matches, step 3 of 3)
Not a screen of its own: Matches shows it while a run is in progress. The shared step header (route dots with step 3
current, "Step 3 of 3", "Mapping your routes", "This usually takes a few seconds."); its back button is labelled "Cancel
matching" and cancels, as system back does. Card with progress bar and three steps (Reading your profile / Comparing
with developers – "Skill sets from the Stack Overflow 2023–2025 surveys" / Ranking career families) – done = green
check that pops, current = ringed dot, waiting = grey outline; TalkBack reads "Reading your profile, done" / "…, in
progress" / "…, waiting". Steps advance on real events (request built, model answered, run saved); a step faster than
400 ms stays on screen that long. Footnote "Compared against 120,450 developer profiles" (the training set; the number
comes from the catalog's `train_rows`). Below the header the route list shows as a skeleton with the real rows' shape
(stops in `pf_soft`, grey bars pulsing every 1.2 s). The bottom navigation stays away.
Cancel: with earlier results, they show again with the snackbar "Update cancelled. These are your earlier matches.";
on a first run, back to Skills. Once the run is saving it can no longer be cancelled: the header says "Almost done.
Saving your matches." and the results follow. Done: the header says "Your map is ready" (announced) and hands over to
the results (see Motion).
Error state: broken-route icon, "PathFinder couldn’t connect", "New matches need an internet connection. Your profile is
saved, so you won’t need to fill it in again. Results from earlier runs still open offline." Buttons "Try again" and,
only when an earlier run exists, "Open earlier results". Back (button or system) goes to the earlier results, or to
Skills on a first run.

### 5. Matches
"Your matches" + "Based on N skills, <education> and Y years of coding." While offline, a caption under it says when
the stored results were made: "Results from 13 Oct 2026" (Saved writes run dates the same way).
After the answers were changed on Profile, the header adds a soft banner: "Your answers changed since these matches."
with a secondary "Update my matches" (a new run, as from Profile). Offline the button is disabled with "Available again
when you're online" under it. Showing or hiding the banner redraws the header only, so an open row stays open.
Route list: "You are here" origin node → **closest match card** (primary bg, "Closest match", family name, big %,
a **lead line** under them (PF.Small, `pf_on_primary_soft`): "12 points ahead of Data & AI" when the gap to the next
family is 10 points or more, "Close call: Data & AI is 3 points behind" under 10, "Close call: tied with Data & AI" at 0,
nothing when there is one result; "Python, SQL and PostgreSQL carry most of this match.", a text button "What does this
score mean?" with an info icon (`pf_on_primary` on the fill, 48dp), white "Explore this route" button) → other five
families as stops (stop size by strength), each a row with name, short reason and %, **expanding in place** to show roles, "You already have"
(green), "Worth adding" (primary) and "Open details". One open at a time; state announced (expanded/collapsed).
Note box: "These scores compare your skills with developers in the Stack Overflow 2023–2025 surveys. Use them to start a
conversation with the Careers Office, not to close one." Empty state: "No matches yet" + "Build my profile".
A row under 10% shows "Little overlap with your skills yet" in place of its reason.
**How to read your scores** (bottom sheet from the text button, opens fully, scrolls at large type, Close button;
the handle is decorative and hidden from TalkBack; no slide when animations are removed). Headings (title, "How
PathFinder works") are marked as headings. Lines in order: what a score is and is not; "When PathFinder's top score is
between 0% and 40%, the top family matched the developer's actual job family about 6 times in 10." (only when
`calibration.json` has a band for the top score and the run was scored by the model the file measured (same
model version); never says "10 times in 10" unless every test row was right);
the early-career caveat (only for 2 years of coding or fewer); the Careers Office line; then "Compared with
120,450 developers in the Stack Overflow developer surveys" (the model's training rows), "Age, gender and country are not
used" and "Scores can change when you add skills". `calibration.json` comes from `ml/check_model.py --export-calibration`
(five bands, 2025 test rows, plus the 0-2 years figure); if it is missing the calibration line is left out.

### 6. Career family
Primary hero (bottom corners 28): back, Save/Saved toggle, "Your closest match" or "Career family", name (full width, at
most two lines at 100% text), the % under the name (`PF.Number` 40sp) with its caption directly under it ("Resemblance to
developers in this family", caption size, `pf_on_primary_soft`, balanced wrap), one-line description. The hero never
changes height. Saving confirms in a snackbar instead: "Saved. Find it in Saved, even offline." or "Removed from Saved.",
each with Undo, `pf_on_primary` text on `pf_banner`, above the gesture bar. The toggle keeps one width: its fill changes
colour and its label cross-fades over `EFFECT`, and the filled bookmark pops in from 0.6 on `POP` (removing is a plain
cross-fade). Sections rise in once on arrival (`ENTER`, 50 ms stagger), never again on return.
Sections: **Common roles in this family** (roles as stops on a light
line), **Why it fits you** (green chips with check), **Skills to build next** (soft-filled rows with a small accent flag
and a short why, no outline and not tappable; a
row whose skill is in the family's `in_demand` list adds a third line "In demand in US job ads" in caption size, accent
colour, and TalkBack reads each row as one item including it; under the rows, only when a label shows, a muted caption
credits O\*NET 31.0 data from USDOL/ETA under CC BY 4.0, adapted and not endorsed),
**Does this match feel right?** → Yes, it fits / Not really → *What feels off?* (I would not enjoy this work · I am missing
too many of the skills · These jobs seem hard to find in Kenya · Something else) → thanks + "Change my answer". The chosen
answer fills while the other fades, the reasons arrive 30 ms apart as the card grows, and the thanks cross-fades in. Only
the card's title line is a live region, so TalkBack names each step without re-reading the card.
**Talk it through**: "Take this summary to the Careers Office so an adviser can see what PathFinder suggested and why." +
"Share summary" (system share sheet, plain-text summary).

### 7. Saved
Offline banner (ink bg, wifi-off icon, "You're offline. Everything on this screen still opens. New matches will wait until
you reconnect."). Saved families (icon tile, name, "64% when you saved it", an overflow
with "Remove from Saved", also offered as a TalkBack action; Undo in a snackbar above the bottom navigation puts the family
back with its original score and date). "How your matches moved" timeline: date,
skill count, top family, %, change sentence ("Data & AI moved to the top, ahead of Web development."). "Update my skills"
(disabled offline with "Available again when you're online"). Empty state: "No routes saved yet" + "Build my profile".

### 8. Profile
"Your profile" + "PathFinder matches you on these answers." One content card (soft shadow, not tappable) with three
sections split by soft dividers: Education (label + the answer), Years of coding, and Skills as green check chips in
pick order (up to 12, then a "+N more" chip; TalkBack reads the chips as one line). Each section has a "Change" text
button (read as "Change education", "Change years of coding", "Change skills") that opens About you or Skills in
editing mode. The answers shown are the draft, so a change shows here at once and works offline.
"Update my matches" (primary) opens Matches with a new run when the answers differ from the ones behind the matches on
screen and the phone is online. Otherwise it is disabled with one reason line under it, most fixable first: "Add your education and years of
coding to update your matches", "Pick at least 3 skills to update your matches", "Your matches already use these
answers", "Available again when you're online". After a student joins the study, Update stays available until a
run carries their code (runs record the code they were made under), so someone who already has matches can make a
coded run without changing an answer.

**Study card** (Phase 2; only in builds made with a study key, so most installs never show it). Last on Profile:
`bg_card_outline` panel, 20dp padding, one full-width `Widget.PF.Button.Secondary`.
- Not joined: `PF.Title` heading "Taking part in the PathFinder study?" + "Enter study code".
- Joined: "Study code P07. Your answers are shared with the PathFinder team." (body size, ink, polite live region so
  TalkBack reads it once on joining) + "Stop sharing". Stopping takes effect at once with no confirmation: nothing more is
  sent, and the student can join again with the same code.
- Only runs and answers created after joining carry the code and are synced; earlier ones stay on the phone. So a
  participant joins first, then updates their matches.

**Join dialog** (`MaterialAlertDialogBuilder`, theme `ThemeOverlay.PF.AlertDialog`, set as `materialAlertDialogTheme`):
title "Join the study" (Space Grotesk Bold 20, ink); body "Your skills, matches and feedback answers will be stored by
the PathFinder team under this code. Your name and contact details are never sent." (DM Sans 16, muted); one field
with the hint "Study code, for example P07" (capitals keyboard, lower case accepted and upper-cased); actions "Cancel"
and "Join study". A code that doesn't match `P` + two digits (P00 to P99) shows "Use the code the PathFinder team gave you, like P07"
under the field and the dialog stays open; typing clears it.
- Surface is `pf_surface` with Material's elevation tint off (Material's own dialog container is a lavender grey).
- Actions use `Widget.PF.Button.Text` (`pf_accent`). Material's default `colorPrimary` text is 2.7:1 on the dark
  surface. Inside the overlay `colorPrimary` is `pf_accent`, because a dialog only draws text and lines with it (cursor,
  handles), never a fill.
- Measured on the emulator (text on surface). Light: title 9.5:1, body 7.6:1, actions 5.9:1, error 6.5:1. Dark: title
  12.6:1, body 7.0:1, actions 7.6:1, error 8.5:1.

## Accessibility checklist (ui-ux-pro-max pre-delivery, applied)
Contrast ≥ 4.5:1 for text; icon-only buttons labelled; decorative images hidden from TalkBack; live regions for hints,
progress and feedback; headings marked; selection state not by colour alone (check icons, text); 48dp targets; reduced
motion respected; safe areas handled (edge-to-edge insets in MainActivity).

## Earlier drafts (history)
- Draft 1: teal #0F766E, Sora + Public Sans, cards with score rings (canvas top row).
- Draft 2: taste-skill pass – Geist/Geist Mono, monochrome + emerald #047857, hairline lists (canvas middle row).
- Figma v1/v2: violet → teal, Lexend Deca; v2 tokens + components only.
- Draft 3 (this): route map, #0369A1 on #F0F9FF, Space Grotesk + DM Sans. Figma snapshot (pre-polish):
  https://www.figma.com/design/vAmBfvsOAlK976rxNQWSvQ
