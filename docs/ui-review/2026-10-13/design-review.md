# PathFinder - Assessment A: Design Review (design director)

Scope: native Android app (Kotlin, XML views, Material Components 1.12), all nine screens plus states.
Evidence: the screenshots listed in the brief (Pixel 10 Pro XL emulator, light/dark, 100%/200% text), and the
source in `app/src/main/java/ke/ac/strathmore/pathfinder/ui/*.kt`, `MainActivity.kt`, `AppViewModel.kt`,
`res/layout`, `res/anim`, `res/animator`, `res/values*`. Modes: Welcome = Persuade, everything else = Operate.
Screenshots predate the open PR (255 options with "Show all", "Tools" tab instead of "Platforms", demo notice
removed, study-code card on Saved). Where the PR changes a finding, I say so.

---

## 1. Design specificity verdict

**The motif is specific. The parts below it are not.**

- **What carries it.** The transit-map idea runs through the whole app, which is rare for a student project.
  It shows up on the Welcome map (01_welcome), the step progress drawn as stops (02_about), the
  "You are here" trunk on Matches (05_matches), roles as stops on Career family (07_family) and run history as
  a timeline (11_saved). The copy uses the same language: "Mapping your routes", "Explore this route",
  "Your map is ready". Remove the brand name and you can still tell what product this is. That passes the
  swap test.
- **What doesn't.** Under the motif, the components are standard: white rounded cards with a soft shadow,
  pill chips, filled blue buttons, a pale blue background. Every colour token is a Tailwind default
  (`#F0F9FF` sky-50, `#0369A1` sky-700, `#BAE6FD` sky-200, `#E0F2FE` sky-100, `#0C4A6E` sky-900, `#475569` slate-600,
  `#CBD5E1` slate-300, `#15803D`/`#DCFCE7`/`#14532D` green-700/100/900). The brand is pinned, so I'm not asking
  for new colours. It does mean the route motif has to do all the identity work, and on the key screen it does
  less than it promises.
- **Metaphor gap on the screen that matters most.** Welcome draws *branches* from "You" to three
  destinations. Matches turns them into *one straight line* with families as stops one after another
  (05_matches). On a transit map that means "ride through Web development to reach Data & AI, then DevOps".
  The families are alternatives, not a sequence. The one moment where the map should look most like a map is
  the moment it looks least like one.
- **Nothing local.** No Kenyan or Strathmore detail shows up in the visual language. The Careers Office
  handoff exists only as copy ("Talk it through"). That's fine for the deadline, but it's a missed chance for
  character.

---

## 2. Nielsen heuristics

| # | Heuristic | Score | Key issue |
|---|-----------|-------|-----------|
| 1 | Visibility of system status | 3 | Good step progress, live hints and save confirmation. But the Matches header describes the *live* profile, not the profile the results came from (MatchesFragment.kt:42-44), so after a Profile edit it misreports what the scores are based on. |
| 2 | Match between system and real world | 3 | Plain, honest copy and a familiar metaphor. "45%" gets no interpretation where it's read. "Platforms" (fixed by the PR) and survey wording like "Bash/Shell (all shells)" leak survey jargon. |
| 3 | User control and freedom | 2 | The Profile tab drops you into Step 1 of the wizard with no cancel or revert, and edits leak into the results header. You can't unsave from the Saved list. After "Not really" there is no way back to "Yes" without picking a reason. |
| 4 | Consistency and standards | 3 | Tokens and components are used consistently. But Profile is an action posing as a tab. A dashed outline plus "+" on non-tappable rows breaks the spec's own "outlines only on tappables" rule. Back controls are bespoke rather than M3 top app bars. |
| 5 | Error prevention | 3 | Good gating: Continue needs an education level, Find needs 3 skills. Years silently defaults to 1 (AppViewModel.kt:27) for the model's strongest feature. |
| 6 | Recognition rather than recall | 3 | Chips, the picks tray, search across categories and the subtitle recap all help. The meaning of the % is explained only once, at the bottom of Matches, then repeated bare on Career family, Saved and history. |
| 7 | Flexibility and efficiency | 2 | Returning users land on Matches (good). But you can't edit only skills from Matches (Profile forces Step 1), past runs can't be opened, and nothing can be compared. |
| 8 | Aesthetic and minimalist design | 3 | Restrained, one bold element per screen. Large dead zones on Skills, the Matching done state and Saved. Hint lines repeat what disabled buttons already say. |
| 9 | Error recovery | 3 | The error state offers Try again and Open earlier results. The copy blames connectivity for every failure, and "Open earlier results" on a first run leads to an empty Saved screen. |
| 10 | Help and documentation | 2 | Good inline help ("Zero is fine", the scores note). Nothing explains what a score means or how the model works where the user needs it. |
| **Total** | | **27/40** | **Acceptable** (top of the band). A solid base; the results moment and the IA need work. |

---

## 3. Cognitive load

Checklist: **3 of 8 fail, so moderate load.**

- **Pass:** single focus, grouping, visual hierarchy, one decision at a time, progressive disclosure (rows
  expand in place, reasons appear only after "Not really", search hides tabs).
- **Fail: chunking and minimal choices.**
  - Education has 6 options (02_about). That's inherent to the question and acceptable, but over the line.
  - Languages shows 16 chips at once and Databases 9 (03_skills, 03_skills_db). After the PR the catalogue
    grows to 255; "Show all" per tab is the right progressive-disclosure move, provided the first view stays
    at about 12 options or fewer and is ordered by how common each is among *students*.
  - Years has 6 quick picks plus a stepper: two input methods for one number.
- **Fail: working memory.** The only explanation of the score ("These scores compare your skills with
  developers...") sits at the very bottom of Matches, below the fold (05_matches_scrolled). The same number
  then appears large and bare on the Career family hero (07_family), on Saved ("45% when you saved it") and in
  run history. The user has to carry the meaning across screens.
- **Decision points with more than 4 visible options:** education (6), Languages (16), Databases (9),
  year presets (6 + stepper), matches (6 families; acceptable because they're ranked).
- **Extraneous load to remove:**
  - Two names for one destination: "Explore this route" and "Open details".
  - "Profile" opens a wizard titled "Step 1 of 3".
  - The `<education>` label is lowercased into the subtitle, producing sentences like
    "Based on 4 skills, at university, no degree yet and 2 years of coding."

---

## 4. Emotional journey (peak-end)

| Screen | Feeling | Notes |
|---|---|---|
| Welcome (01) | Curious, invited | A strong opener. The map draws itself and the copy is warm and short. The CTA doesn't arrive until 1.4s (WelcomeFragment.kt:162) and is invisible but tappable until then. |
| About you (02) | Calm, low effort | Clear. Years is quietly pre-set to "1 year", so the user never makes that call. |
| Skills (03) | Mild effort, then "is that all?" | Only 16 languages and a big empty half-screen (pre-PR). Every chip tap makes the grid reflow. **Valley 1:** fiddly, and a bit thin. |
| Matching (04) | Anticipation, then **dead air** | The skeleton promises a route list, then vanishes on Done (MatchingFragment.kt:86). You get an empty screen and an extra "See my matches" tap, with "Cancel" still showing (04_matching_done). **Valley 2, the worst one:** it sits right before the peak and drains it. |
| Matches (05) | **PEAK** (muted) | The trunk-grow reveal and the big primary card are the payoff. But the headline number is "45%" with no meaning attached, which can read as a failing grade. The bottom nav pops onto the *outgoing* screen first (05_matches_reveal). The peak lands at about 60% strength. |
| Row expand (06) | Satisfying | Useful contents. The height snap and the plain comma lists make it feel like a form, not a map. |
| Career family (07-08) | Engaged, respected | The best-written screen: roles as stops, "Why it fits you", honest feedback, the Careers Office handoff. The entry transition glitches: white status icons over a light screen and the list jumping under the status bar (07_family_transition). |
| Saved (09-11) | Flat | Mostly empty, and one run reads "Your first run." **Valley 3:** a quiet end to the session. |
| Profile tab (12) | Confused | "I tapped my profile and I'm back in onboarding, and the tabs are gone." **Valley 4.** |

**End:** for most sessions the last meaningful act is Share summary or feedback on Career family. That's a
good end, but it sits at the bottom of a long scroll. The peak-end rule says to protect two things: the
Matches reveal (fix the dead air before it and the unexplained number in it) and the handoff (bring it
closer).

---

## 5. Strengths

1. **One authored idea, carried with restraint.** The route motif appears exactly where it means something
   (origin, progress, ranking, roles, history) and nowhere as decoration. The copy is unusually honest for a
   recommender: "Use them to start a conversation with the Careers Office, not to close one." and "Answers
   like this show us where the model misses for Kenyan students." That builds trust with exactly the user
   who should be sceptical.
2. **A real motion system, not sprinkled effects.**
   - Shared easing tokens (`EaseOut` / `EaseInOut`, Ui.kt:24-26).
   - Press feedback scaled by surface size (`press_scale` 0.97 vs `press_scale_soft` 0.985).
   - A haptic grammar: `tick()` for selections, `confirm()` for commits.
   - One orchestrated reveal per screen.
   - Exits faster than entrances (slide-out 200-220ms vs slide-in 280ms; collapse is instant).
   - Every flourish is gated on `motionEnabled()`.

   Most production apps don't have this.
3. **Solid groundwork on states and accessibility.**
   - Gated CTAs with live-region hints that count down ("Pick 1 more to continue").
   - `stateDescription` and renamed accessibility actions on expandable rows ("Show details" / "Collapse")
     and on the top card ("Explore this route").
   - A Room-backed Saved screen with an offline banner.
   - A dark theme built on a real role split (`pf_primary` for fills, `pf_accent` for text and lines), which
     holds up in 20_dark_matches and 21_dark_family.

---

## 6. Priority issues (ranked)

No P0 was verified on the captured device. Issue 4 may be P0 on compact phones (see the estimate there).

### [P1] 1. The headline number has no meaning where it's read
- **Screen:** Matches top card, Career family hero, Saved, run history.
- **Evidence:**
  - "Closest match ... 45%" (05_matches, 07_family). The only explanation is the note at the end of the list
    (05_matches_scrolled).
  - Low rows still say "Python leads here" at 3% (05_matches; MatchesAdapter.kt:321).
  - Demo scores add up to 101.
- **Impact:** A student reads 45% either as a failing grade ("I'm not even half a web developer") or as a
  45% chance of success. The ML doc says scores are resemblance, high scores are roughly calibrated, and low
  scores understate. The UI throws that away at the peak moment. It's the single biggest risk to perceived
  accuracy, which is what Phase 2 measures.
- **Fix:**
  - Lead with a qualitative read and the margin, not the raw number. For example: "Clear lead: 15 points
    ahead of Data & AI" when the gap is 10 or more, otherwise "Close call between Web development and Data & AI".
    Keep the % as a secondary figure.
  - Add a one-line "How to read this" link under the number on the top card. It opens a bottom sheet with
    the plain-language calibration (from ML_PIPELINE §4b: "When the top score is above 80%, it was right 9
    times in 10").
  - Hide reason text on rows under about 10%, or change it to "Little overlap with your skills yet".
  - Repeat a short "resemblance, not odds" caption on the Career family hero.

### [P1] 2. Transitions break at every top-level boundary
- **Screen:** Matching to Matches, Matches to Career family, back.
- **Evidence:**
  - `MainActivity.kt:169-174` toggles the bottom nav and re-pads the root inside `onDestinationChanged`,
    which runs at the *start* of the transition.
  - Result 1: the nav bar appears on the outgoing Matching screen and pushes "See my matches" up about 56dp
    mid-fade (05_matches_reveal).
  - Result 2: going to Career family, the top inset is dropped for the full-bleed destination
    (`applyInsets`, :190-198). The outgoing Matches list jumps up under the status bar.
  - Result 3: `FamilyFragment.kt:66` (`updateStatusBar(0)`) flips the status icons to white immediately, so
    they disappear over the light Matches screen (07_family_transition).
  - On the way back, `onDestroyView` flips the icons dark while the blue hero is still on screen.
- **Impact:** Three layout or chrome jumps at the start of every key transition. This is the main reason the
  app feels like a well-made student app rather than a polished one, and it lands on the peak moment.
- **Fix:**
  - Change nav-bar visibility and insets after the transition ends (`FragmentManager.OnBackStackChangedListener`
    plus a post-transition callback), or animate the nav bar with a 200ms slide or fade synced to the
    fragment transition.
  - Apply status-bar insets per fragment instead of as root padding, so the exiting fragment keeps its inset.
  - Flip status-icon appearance at transition end.
  - Best version: use `MaterialContainerTransform` from the closest-match card to the Career family hero. The
    card becomes the hero, which is the one transition this concept is begging for.

### [P1] 3. "Profile" is a verb pretending to be a place, and it corrupts the results header
- **Screen:** bottom nav (12_profile), Matches header, Career family "Why it fits you".
- **Evidence:**
  - `menu/bottom_nav.xml` maps Profile to `aboutFragment`. Tapping it opens "Step 1 of 3" and the tab bar
    disappears.
  - Edits write straight into the shared view model. If the user backs out without re-running, Matches says
    "Based on N skills, <new education> and Y years" (MatchesFragment.kt:42-44 builds it from
    `vm.profile()`), and Career family lists skills from `vm.skills.value` (FamilyFragment.kt:139, 151).
    Neither comes from the run the scores came from.
- **Impact:** Users who want to *look at* their profile are thrown into onboarding. The results then describe
  a profile they weren't computed from, which is a quiet honesty failure in a study about perceived accuracy.
- **Fix:**
  - Make Profile a real top-level screen: a summary of education, years and skills, each with "Edit", plus
    one "Update my matches" button. Edits are a draft until that button is pressed.
  - Store the profile with each run (it's already in `RunEntity.profileJson`) and render headers and "Why it
    fits you" from the run's profile.
  - When the draft differs from the last run, show a banner on Matches: "Your profile changed. Update your
    matches."
  - "Update my skills" on Saved should jump to the Skills step with education and years kept.

### [P1] 4. At 200% text, pinned headers leave almost no working area
- **Screen:** Skills, About you, Welcome.
- **Evidence:**
  - Skills pins the step header, search and category tabs; only the chips scroll (fragment_skills.xml:8-68,
    scroll at :70). At 200% the chip viewport is about 25% of a 6.8" screen (32_fs2_skills). The search
    placeholder is clipped ("For example Python or Rea").
  - About you pins the header while the education list scrolls underneath with half-cut rows (31_fs2_about).
  - Welcome map labels are sp text positioned over a fixed-ratio image. They overlap the routes and spill
    outside the card ("You", "DevOps & cloud").
  - The step label breaks mid-word: "Your backg / round" (30_fs2_welcome_bottom).
- **Impact:** The low-vision path is the hardest path. Estimate: on a common 360x780dp budget Android at 200%,
  pinned header (about 545dp, more with a 3-line title) plus footer (about 170dp) leaves zero chip rows. That
  would make Skills uncompletable (P0 for that user). Verify on a 360dp emulator.
- **Fix:**
  - Move the step header into the scrolling content, or use `AppBarLayout` with `scroll|enterAlways`. Keep
    only the search field (and tabs) sticky.
  - Let the footer hint collapse when the button is enabled.
  - Welcome: put the route labels outside the drawing, or cap their scale with
    `autoSizeTextType="uniform"` within a max.
  - Step labels: allow wrapping at word boundaries (`breakStrategy="balanced"`, no fixed width), and stack
    the three steps vertically when the font scale is 1.5 or more.

### [P2] 5. The peak sits behind a dead screen and an extra tap
- **Screen:** Matching done (04_matching_done).
- **Evidence:**
  - On Done the skeleton is set to `GONE` (MatchingFragment.kt:86). About 55% of the screen goes empty, then
    "See my matches" rises (:96).
  - "Cancel" stays visible after the work is finished.
  - The progress bar lags behind the ticked steps (04_matching_b).
  - The stages are partly staged waits: `delay(600)` and `delay(500)` (AppViewModel.kt:76, 80).
- **Impact:** Anticipation peaks and is then wasted. The preview of the route list, which is a promise of the
  result, disappears instead of *becoming* the result.
- **Fix:**
  - On Done, keep the skeleton, cross-fade it into the real route list, and auto-advance to Matches after
    about 400ms. Keep a "See my matches" button only as a fallback for TalkBack users (announce "Your map is
    ready").
  - Hide Cancel on Done.
  - Let the bar finish before the third check lands.

### [P2] 6. The reveal doesn't do what its comment says
- **Screen:** Matches.
- **Evidence:**
  - The comment at MatchesFragment.kt:58-60 says "each stop pops as the line reaches it". In fact the stops
    pop on a fixed `150 + i*120ms` stagger (:97-101), independent of the trunk's eased 1100ms growth (:84-94).
  - With `EaseInOut` (0.65,0,0.35,1) the line is still slow when stops 2-4 pop, so they appear about
    100-150ms *before* the line arrives. The effect is "dots, then a connecting line", not "the line arrives
    and the stop lights up".
  - The top % is static.
  - There's no haptic at the climax.
- **Impact:** The single most important animation in the app reads as generic staggered list motion instead
  of a route being drawn.
- **Fix:**
  - Record each stop's centre Y. In the trunk's update listener, call `pop()` on a stop the frame `y` passes
    its centre, and start that row's slide at the same moment.
  - Count up the top-card % (0 to 45 over about 600ms, `tnum`, `EaseOut`) as its stop lands, and fire
    `confirm()` there.
  - Keep the total at or under 1.2s, all inside the existing `motionEnabled()` gate.

### [P2] 7. Matches flattens the branches into one line
- **Screen:** Matches (05_matches) vs Welcome (01_welcome).
- **Evidence:** A single trunk with families as successive stops; Welcome draws branches.
- **Impact:** The metaphor implies a sequence (pass Web development to reach Data & AI). That's wrong for
  alternatives, and the product's one distinctive idea loses its force at the payoff.
- **Fix:**
  - Keep the vertical list (it's right for an accessible, scannable ranking), but draw each family as a short
    branch spur leaving the trunk, with spur weight (and optionally length) by score.
  - Or change the trunk to the user's own line ("You") with families as interchange branches.
  - The top card becomes the thickest branch, echoing the thick primary route on Welcome.

### [P2] 8. Expand-in-place snaps and forgets
- **Screen:** Matches rows (06_row_expanding, 06_row_expanded, 10_back_transition).
- **Evidence:**
  - `renderOpen` toggles `details` from GONE to VISIBLE (MatchesAdapter.kt:290), so the card height jumps in
    one frame.
  - The default item animator then moves the rows below on its own 250ms timeline, so for that window the
    next card overlaps the newly shown content.
  - Opening one row collapses the other in the same frame (two rows moving).
  - Expansion state lives in the adapter, so returning from Career family resets it (10_back_transition shows
    Data & AI collapsed again).
- **Fix:**
  - Animate the height: `TransitionManager.beginDelayedTransition(recyclerView, ChangeBounds().setDuration(220))`
    before the notify, or a `ValueAnimator` on the measured height, with the existing child fade riding on
    top.
  - Collapse the previous row over 150ms.
  - Keep `expanded` in the view model or `SavedStateHandle`.
  - Lay "You already have" / "Worth adding" out as small chips (as the spec says) rather than comma lists.

### [P2] 9. Chip selection reflows the grid; the picks tray jumps
- **Screen:** Skills (03_skills to 03_skills_two to 03_skills_three).
- **Evidence:**
  - A checked chip gains a check icon and switches to SemiBold (SkillsFragment.kt:127-133; `checkedIcon` in
    `Widget.PF.Chip`). Every chip after it shifts: JavaScript, TypeScript and Java all move when Python is
    picked.
  - The tray is rebuilt and sorted alphabetically on every change (:138-139). A new pick lands mid-tray,
    possibly off-screen, with no entrance.
  - The tray appearing grows the footer by about 56dp in one frame, shrinking the chip viewport.
  - `pop()` (ViewPropertyAnimator on scale) runs at the same moment as the `press_scale` release
    ObjectAnimator on the same properties, so two animators fight over scaleX/Y.
- **Impact:** With 255 options after the PR, targets that move under the thumb cause mis-taps. The tray loses
  the "I just added this" feedback.
- **Fix:**
  - Keep chip width constant across states: reserve the icon slot in both states, or show selection by fill
    plus an icon that replaces equal-width padding. Keep text weight constant.
  - Append picks in pick order, `pop()` the new tray chip and `smoothScrollTo` it.
  - Animate the footer height (`LayoutTransition.CHANGING`).
  - Drop `pop()` or `press_scale` on chips; one scale driver per view.

### [P2] 10. Platform conformance: predictive back, Material transitions, snackbars
- **Screen:** app-wide.
- **Evidence:**
  - No `android:enableOnBackInvokedCallback="true"` in AndroidManifest.xml, and all screen transitions are
    tween `res/anim` files. Predictive back can't scrub those, so Android 14-15 users get no back preview.
  - Transitions are home-made slide-plus-fade rather than M3 shared axis or fade-through.
  - Save and unsave give no snackbar (and unsave has no undo).
  - `motionEnabled()` doesn't gate the navigation anims. Historically, legacy view Animations aren't scaled
    by the animator duration scale, so check that screen slides actually cut under "Remove animations".
- **Fix:**
  - Opt in to predictive back.
  - Move to `MaterialSharedAxis(X)` for wizard steps, `MaterialFadeThrough` for tabs and
    `MaterialContainerTransform` for card to hero. These are Transition-based, so they're seekable and honour
    the system scale.
  - Add a snackbar on save ("Saved. View") and on unsave ("Removed. Undo").

### [P2] 11. Years spent coding defaults to 1 without the user choosing
- **Screen:** About you (02_about: "1 year" is selected before any interaction).
- **Evidence:** `val years = MutableStateFlow(1)` (AppViewModel.kt:27). Continue only checks education
  (AboutFragment.kt:286-289).
- **Impact:** YearsCode is the model's strongest predictor, and 0-2 years is where it's weakest
  (ML_PIPELINE §4a). A first-year student who skims sends "1" by default, and the app can't tell a choice
  from a default.
- **Fix:** Start unset (show an em dash, with no preset chip selected) and gate Continue on both answers. The
  hint becomes "Choose your education and years to continue". The "Starting out? Zero is fine." help text
  already covers the hesitant user.

### [P3] 12. False affordances on Career family and in expanded rows
- **Screen:** Career family "Skills to build next" (07_family_2), Matches "Worth adding" (06_row_expanded).
- **Evidence:**
  - Gap rows have a dashed outline and a "+" icon (item_gap.xml:7, 15) but aren't clickable. The
    DESIGN_SPEC rule is "outlines only on things you can tap or type in".
  - The "Worth adding" list is accent blue (item_match_other.xml:175), which reads as links.
- **Fix:** Either make gap rows do something (expand a one-line "why and where to start", or add the skill
  to a "to learn" list on Saved), or drop the outline and "+" for a soft fill with a "to learn" icon. Use ink
  or muted text for "Worth adding", or render both lists as chips.

---

## 7. Persona red flags

**Jordan (first-year student, first time using a recommender)**
- **The number.** Sees "Closest match 45%" and freezes: is 45 good? Nothing nearby says so (05_matches).
- **Profile tab.** Taps it expecting to see their answers and lands in "Step 1 of 3" with no tab bar
  (12_profile). Assumes the results were lost.
- **"Platforms" tab** (pre-PR). Expects Android/Windows and finds AWS and Azure. Survey strings such as
  "Bash/Shell (all shells)" and "Firebase Realtime Database" read as someone else's form.
- **Years.** Never touched; submitted as 1 year.
- **Two names, one action.** "Explore this route" and "Open details" go to the same place.
- **Feedback dead end.** After "Not really", wanted to say what exactly felt off. "Something else" takes no
  text and records only "Something else".
- **The gap rows look like buttons.** Taps "+ TypeScript" and nothing happens (07_family_2).

**Sam (TalkBack, 200% text, low vision)**
- **Skills.** Header, search and tabs are pinned; at 200% the chips get about a quarter of the screen,
  likely none on a compact phone (32_fs2_skills).
- **About you.** Rows scroll under a pinned header and are half-hidden (31_fs2_about).
- **Welcome.** Map labels overlap the lines and fall outside the card; "Your backg / round" breaks mid-word
  (30_fs2_welcome_bottom).
- **Matching steps.** Done, current and waiting are shown only by icon and colour; the icon
  `contentDescription` is null (MatchingFragment.kt:118). TalkBack reads three labels with no state. Only the
  title change is announced.
- **Feedback card.** The whole card is a polite live region (fragment_family.xml:98), so every step re-reads
  the full card.
- **Category tabs.** Custom LinearLayouts with "Selected" state but no tab role or position ("tab 2 of 4").
  The tabs container gets a contentDescription, which can swallow its children on some TalkBack versions.
- **Positive:** expandable rows announce Expanded/Collapsed with renamed actions, and the top card announces
  name, percent and reason. Good.

**Casey (budget phone, one hand, interrupted)**
- **Process death.** Profile, skills and years live in plain `MutableStateFlow`s with no `SavedStateHandle`
  (AppViewModel.kt:26-28). If a low-memory phone kills the app mid-onboarding while Casey answers a message,
  the picks are gone and the app restarts at Welcome.
- **Reach.** Save sits top-right on the Career family hero, the hardest spot to reach one-handed on a tall
  phone. There's no snackbar to confirm it from the bottom.
- **Waiting.** Matching runs about 1.1s of staged waits, then needs one more tap (04_matching_done). On a
  real network that's spinner time plus a tap.
- **Delayed CTA.** Welcome's main button fades in at 1.4s and is tappable while invisible.
- **Keyboard.** Search hides the footer while the keyboard is up (deliberate). After a search Casey must
  dismiss the keyboard to see "Find my matches". Acceptable, but say so with the keyboard's action key.

---

## 8. Minor observations

- **Splash status bar.** Icons are white on the light splash (30_fs2_welcome). Set the splash theme's
  `windowLightStatusBar`.
- **Welcome steps.** "1 Your background" is drawn filled (active) before the user starts. Use three equal
  outlines, or fill step 1 only on About.
- **Welcome emphasis.** The map makes Data & AI the thick, strong route. Most students (68.9% baseline) will
  land on Web development, so screen one primes an expectation screen five contradicts. Neutralise it, or
  make the thick route an unlabeled "Your route".
- **Hard-coded map labels.** "Data & AI", "Web development", "DevOps & cloud" and "You" are written into
  fragment_welcome.xml:66-75 instead of strings.xml. Step names, hints and feedback text are also hard-coded
  in Kotlin (Ui.kt:71-72, SkillsFragment.kt:157-161, FamilyFragment.kt:41-46).
- **Hero wrap.** The Career family hero name (38sp) shares a row with a 40sp score, forcing
  "Web / development" onto two lines (07_family). Put the score under the name, or shrink the score.
- **Space Grotesk "1".** The flagged "1" in tabular figures makes "10%" read oddly at 34sp (05_matches).
  Consider the font's alternate 1 or DM Sans tabular for the numbers.
- **Subtitle grammar.** The subtitle lowercases the education label, so "Something else" becomes
  "Based on 4 skills, something else and 2 years of coding." Write a dedicated phrase per option.
- **Error copy.** The error state always says "need an internet connection" whatever the cause.
  "Open earlier results" shows even when no earlier run exists.
- **Saved.** You can't open a past run's full results from history, and you can't unsave from the list. The
  single-run timeline is a lone dot with no line (11_saved): fine, but a lot of empty space follows.
- **Dark mode.** The white pills ("Explore this route", "Saved") are the brightest objects on dark screens
  (20_dark_matches, 21_dark_family). Consider `pf_on_primary_soft` or 92% white for the pill fill in night
  mode.
- **Matching progress.** The bar sits at 0 while step 1 is already "current" (04_matching_a). Start at a
  small value.
- **Years stepper.** The number fades in from the direction of change (nice), but the old value doesn't
  leave, so it reads as a flicker. Roll the old value out the opposite way over 120ms.
- **Pinned header edge.** Once Matches scrolls, the clipped content edge sits flush under the status bar with
  no scrim or hairline (05_matches_scrolled). A thin scrim like the Career family one would match.
- **PR effects.** The PR's 255 options and "Show all" raise the stakes on issue 9 (reflow) and the
  chunking failure. The "Tools" rename fixes the "Platforms" ambiguity. Removing the demo notice moves the
  route closer to the top fold, which is good.

---

## 9. Questions to consider

1. What if Matches *were* the Welcome map, redrawn with the user's own branches? Screen one makes a promise
   ("routes from You"); screen five could keep it literally, with the closest match as the thick line.
2. If 45% is the best the model can say about a typical student, should the hero lead with a number at all?
   Or should it lead with the *gap* and the three skills behind it, and let the percentage be one tap deep?
3. Is "Profile" a place or a verb? If it's "update my matches", why is it a tab, and why does Saved carry the
   same button? What would a two-tab app (Matches, Saved) with the profile summarised at the top of Matches
   feel like?
