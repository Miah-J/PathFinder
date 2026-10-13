# World-class UI and motion – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** DRAFT – awaiting approval (13 Oct 2026). Nothing below is implemented. Branch `ui-world-class` in the worktree
`D:\Projects\PathFinder-worktrees\ui-world-class` holds this plan, the evidence and the motion reference only.

**Goal:** Make PathFinder feel like a top-tier native Android app. Every tap answers within 100 ms and nothing jumps. The
results moment is one authored, honest reveal ("the route draws itself"). The score means something where it is read.
Screens move the way Android users expect, including predictive back.

**Architecture:**
- **Motion system.** One Kotlin file of motion tokens holds Material 3 easing, M3 Expressive spring values and durations.
  The same numbers drive the GSAP motion reference in `docs/motion-reference/`. A semantic haptics helper uses
  `HapticFeedbackConstantsCompat`.
- **Transitions.** Material transitions replace the `res/anim` tweens: shared axis X for onboarding, Z for detail,
  fade through for tabs. Predictive back is on. Insets and the bottom nav bar move out of the activity's root padding so
  that no transition jumps.
- **The route.** A `RecyclerView.ItemDecoration` draws the trunk, branches and stops from one progress value. That makes
  "the stop pops when the line reaches it" exact. The Matching screen becomes the loading state of Matches, so the
  skeleton turns into the result instead of vanishing.
- **Honest scores.** A calibration asset from the ML side backs a "What does this score mean?" sheet, a lead or
  close-call line, and an early-career caveat.

**Tech Stack:** Kotlin 2.0.21, XML views + ViewBinding (no Compose), Material Components 1.13.0 (from 1.12.0),
Fragment 1.8.9, Navigation 2.8.9, AndroidX Transition 1.5 (transitive), DynamicAnimation 1.1.0 (transitive with Material
1.13), core-splashscreen 1.0.1, JUnit 4 + kotlinx-coroutines-test 1.9.0. Motion reference: HyperFrames 0.8.149 + GSAP
3.14 (HTML, rendered to MP4).

**Spec:** No separate spec. The decisions are in §1, argued from the evidence in §0. `docs/DESIGN_SPEC.md` stays the
design source of truth, and each task updates its section. The project rules in `CLAUDE.md` apply.

---

## 0. Evidence (13 Oct 2026)

Everything cited is in `docs/ui-review/2026-10-13/` on this branch.

| Source | What it is |
|---|---|
| `screens/*.png` | 18 emulator captures of the current app (Pixel 10 Pro XL image, API 37; light, dark, 100% and 200% text, mid-transition frames). Taken on build `fix/segment-label-fit` (ui-polish + PR #2), before PR #1 |
| `design-review.md` | Impeccable critique, Assessment A, by an isolated reviewer: Nielsen heuristics, cognitive load, emotional journey, personas |
| `impeccable-detector-design-reference.json` | Impeccable detector over `docs/design-reference/*.dc.html` (Assessment B; the detector cannot read Android XML) |
| `career-apps-benchmark.md` | 10 products: O*NET, CareerExplorer, 16Personalities, roadmap.sh, Truity/CareerFitter, LinkedIn Career Explorer, Coursera/Google, Play Store apps, Duolingo onboarding, Fuzu/BrighterMonday. Competitor screenshots stay outside the repo |
| `motion-benchmark.md` | M3 Expressive tokens (from MDC source), Android motion and haptics, Citymapper/Transit/Google Maps, Duolingo, Wrapped, Revolut, Airbnb, Things 3; 15 ranked ideas |
| `android-motion-tech.md` | Views-only implementation research: versions, APIs, pitfalls, upgrade table, risk split |
| `docs/motion-reference/` | HyperFrames + GSAP composition (30 s, 5 scenes) of the target motion, using the exact tokens in Task A1. `npx hyperframes check` passes: 0 errors, 131/131 text contrast checks |

**Scores today.**
- **Nielsen heuristics: 27/40, Acceptable** (top of the band). The weakest are user control, flexibility and help, at 2
  each.
- **Impeccable native audit: 12/20, Acceptable.**
  - Accessibility 2/4: 200% text breaks Skills and Welcome.
  - Performance 3/4.
  - Theming 3/4: the disabled label is 3.9:1, and DM Sans has no `tnum`.
  - Platform conformance 2/4: no predictive back, `R.anim` transitions, Profile is an action rather than a place, no
    snackbars.
  - Adaptivity 2/4: the IME footer snaps.

**What is already better than the field.** The career benchmark agrees with the critique on these:
- One authored motif (the route map), carried with restraint.
- Honest copy.
- Offline results and run history, and no account.
- Empty, loading and error states.
- A real motion system, gated on "Remove animations".

None of the 10 products examined does all of these.

**What is worse, ranked by harm** (screen and source):
1. **The headline "45%" has no meaning where it is read** (05_matches, 07_family). O*NET, LinkedIn and 16Personalities
   all explain fit at the point of reading. Phase 2 measures *perceived* accuracy, so this is the largest risk to the
   study.
2. **Every key transition jumps.**
   - The nav bar appears on the outgoing Matching screen (05_matches_reveal).
   - The Matches list jumps under the status bar as Family opens (07_family_transition).
   - Status icons flip early.
   - Root cause: `MainActivity` changes padding and nav visibility in `onDestinationChanged`.
3. **The peak is drained.** The Matching skeleton vanishes into an empty screen and an extra tap (04_matching_done).
   On Matches, stops pop on a timer, not when the line reaches them (`MatchesFragment.kt:97`).
4. **"Profile" opens Step 1 of the wizard** (12_profile). Edits then leak into the results header, which describes a
   profile the scores were not computed from (`MatchesFragment.kt:42`).
5. **No predictive back.** `res/anim` tweens cannot be scrubbed, and they likely ignore "Remove animations".
6. **Things move under the thumb.**
   - Chips reflow on every pick, which matters more with 255 options after PR #1.
   - The picks tray re-sorts and grows the footer.
   - Row expand snaps.
   - Save grows the hero by a line.
   - The keyboard hides the footer in one frame.
7. **200% text.**
   - Skills leaves about a quarter of the screen for chips (32_fs2_skills).
   - Welcome labels overlap the lines (30_fs2_welcome).
   - "Your backg / round" breaks mid-word.
8. **Years silently defaults to 1.** This is the model's strongest feature and its weakest band (`AppViewModel.kt`).
9. **Matches draws one line through all families, which reads as a sequence.** Welcome draws branches.
10. **Matching pads the model call with `delay(600)` and `delay(500)`.**
11. **Smaller issues:**
    - Dashed "+" rows on Family look tappable but aren't.
    - Two animators fight over chip scale.
    - DM Sans `tnum` is a no-op.
    - The disabled label is 3.9:1.
    - Returning users flash Welcome.
    - Welcome primes Data & AI as the thick route, though most users land on Web.
    - Space Grotesk and the square grid are flagged by the detector as common AI-design defaults. The brief pins the
      font. The grid is replaced in B7.

---

## 1. Decisions

### U1. Refine, don't redesign
**Kept:**
- The Draft 3 route map, the palette, Space Grotesk + DM Sans, sentence-case copy and the colour roles.

**Rejected:**
- **Per-family line colours** (a transit-map habit). The palette is pinned. A colour per family would compete with the
  rule that line weight and stop size only ever mean match strength. Six new colours in two themes would add AA work for
  little gain.
- **The `Theme.Material3Expressive` theme** (MDC 1.14). It restyles buttons, nav and progress across every screen, and
  the spec already fixes those. We take its spring *values* as our tokens instead.
- **Lottie and sound.**

### U2. Motion thesis (Impeccable `animate`)
- **Focal moment, one per app: "The route draws itself."**
  - Matching becomes the loading state of Matches.
  - The skeleton already has the shape of the result.
  - When the model answers: a confirm haptic, then the header fades through and the skeleton slides into place.
  - The trunk then grows from "You". Each stop springs in as the line reaches it, its row slides in, and its % counts
    up.
  - The bottom nav arrives last.
  - Reference: motion reference scene 1.
- **Continuity:**
  - Shared axis X between onboarding steps.
  - Shared axis Z into Career family (seekable, so predictive back can scrub it).
  - Fade through between tabs.
  - Container transform (card becomes hero) is Phase C, because it is not seekable (scenes 3 and 5 are labelled as
    such).
- **Feedback:**
  - One spring per view, semantic haptics, constant-width chips.
  - Reserved space and snackbars instead of growing layouts.
  - Exits faster than entrances.
- **Budget:**
  - Only transform, alpha and canvas drawing on hot paths.
  - The route is drawn by one decoration, so one invalidate per frame.
  - Everything is gated by `motionEnabled()`; springs below API 33 do not check the setting themselves.
- **Reduced motion:** final states instantly. Haptics and live-region announcements stay.
- **Delight thesis:** seeing your own route draw itself should feel like a map being made for you, not a grade being
  handed out.

### U3. Motion tokens (Task A1 implements exactly these)
| Token | Value | Use |
|---|---|---|
| `PRESS` | 100 ms, `STANDARD`, scale 0.97 (controls) / 0.985 (cards) | Finger down (existing `press_scale*`) |
| `EFFECT` | 150 ms, `STANDARD` | Colour, fill, label cross-fades. Never overshoots |
| `EXIT` | 200 ms, `EMPHASIZED_ACCELERATE` | Anything leaving |
| `ENTER` | 300 ms, `EMPHASIZED_DECELERATE`, rise 8–16 dp, stagger 50 ms (max 8 items) | Anything arriving |
| `SCREEN` | 300 ms | Shared axis and fade through (default 450 is too slow next to everything else) |
| `TRUNK` | 900 ms, `EMPHASIZED_DECELERATE` | Route growth |
| `COUNT` | 600 ms, `STANDARD_DECELERATE` | Percent count-up |
| `POP` spring | stiffness 800, damping 0.6 | Stops, check icons, bookmark (M3 Expressive fast spatial) |
| `SETTLE` spring | 700 / 0.9 | Chips, buttons, cancelled back (M3 standard default spatial) |
| `SLIDE` spring | 1400 / 0.9 | Segment indicator, tray neighbours (M3 standard fast spatial) |
| `EXPAND` spring | 380 / 0.8 | Expanded row's stop growing (M3 Expressive default spatial) |
| Curves | `EMPHASIZED_DECELERATE` (0.05, 0.7, 0.1, 1) · `EMPHASIZED_ACCELERATE` (0.3, 0, 0.8, 0.15) · `STANDARD` (0.2, 0, 0, 1) · `STANDARD_DECELERATE` (0, 0, 0, 1) | `EaseOut`/`EaseInOut` in `Ui.kt` are retired |

### U4. Haptics map
Uses `ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.X)`, with automatic fallbacks to API 24 and
no VIBRATE permission.

| Feel | Constant | Where |
|---|---|---|
| `TOGGLE_ON` | `TOGGLE_ON` | Chip picked, family saved |
| `TOGGLE_OFF` | `TOGGLE_OFF` | Chip unpicked or removed from tray, family unsaved |
| `SEGMENT` | `SEGMENT_TICK` | Tab changed, education chosen, years +/- or quick pick, row expanded/collapsed |
| `SEGMENT_REPEAT` | `SEGMENT_FREQUENT_TICK` | Years +/- held (auto-repeat) |
| `CONFIRM` | `CONFIRM` | Results ready, feedback recorded |
| `REJECT` | `REJECT` (skip below API 30, where the fallback is a long buzz) | Matching failed |

No haptic on navigation, bottom nav, Continue or share.

### U5. Scores read honestly
- **Top card:** keep the % (it is the count-up and the brand moment). Add a lead line under the family name:
  - gap of 10 points or more: "12 points ahead of Data & AI";
  - otherwise: "Close call: Data & AI is 3 points behind".
- **Text button on the top card:** "What does this score mean?". It opens a bottom sheet titled "How to read your
  scores", with these lines in order:
  1. "Each score shows how closely your skills resemble developers who work in that family. It is not your chance of
     getting a job or of doing well."
  2. Calibration, shown only when `calibration.json` has a band for the top score: "When PathFinder's top score is
     between %1$d%% and %2$d%%, the top family matched the developer's actual job family about %3$d times in 10."
  3. Early-career caveat, shown only when the run's years are 2 or fewer: "PathFinder is least sure for people in their
     first two years of coding. Treat these as early signals."
  4. "Use your top two or three families to start a conversation with the Careers Office, not to close one."
  5. A second section, "How PathFinder works":
     - "Compared with %1$s developers in the Stack Overflow developer surveys." The number comes from the catalog's
       `trainRows`.
     - "Age, gender and country are not used."
     - "Scores can change when you add skills, because the comparison changes."
- **Rows under 10%:** the reason becomes "Little overlap with your skills yet".
- **Career family hero:** a caption under the score reads "Resemblance to developers in this family".
- **Rejected:** "Strong/Partial resemblance" band labels on the card. They deflate a typical student's 45% without
  helping the choice. The lead/close-call line is the decision aid, and the bands live in the sheet.
- **Calibration source:** the ML owner exports `calibration.json` from `ml/check_model.py` (Task A3). If it is missing,
  the calibration line is simply hidden. A number is never invented.

### U6. Profile is a place; results describe their own run
- **Profile becomes a top-level screen.**
  - It summarises education, years and skills, each with a "Change" link.
  - It has a primary "Update my matches" button and the study-code card (moved from Saved).
  - Edits are a draft until "Update my matches".
- **Matches and Career family render from the run's own profile.**
  - The header and "Why it fits you" both use it.
  - When the draft differs, Matches shows "Your answers changed since these matches." with "Update my matches".
- **Years start unset (null).** Continue needs education and years. "Starting out? Zero is fine." already covers the
  hesitant.
- **The draft lives in `SavedStateHandle`,** so process death on a budget phone does not lose picks.

### U7. Matching becomes the loading state of Matches
**Navigation:**
- "Find my matches" (Skills) and "Update my matches" (Profile) navigate to Matches with `run = true` and clear the stack
  to Matches.

**While loading:**
- **Header and card:** the step header ("Step 3 of 3", title "Mapping your routes") and the three-step card, with the
  footnote "Compared against %1$s developer profiles".
- **Skeleton:** the route list in skeleton mode. The skeleton rows have the result's real geometry.
- **Navigation chrome:** a Cancel pill, and the nav bar is hidden.

**Steps are honest:**
- Step 1 completes when the request is built.
- Step 2 completes when the API answers.
- Step 3 completes when the run is saved.
- Each step shows for at least 400 ms only when it was faster. Nothing waits after the last step.

**Cancel or system back while loading:**
- With an earlier run: show those results and the snackbar "Update cancelled. These are your earlier matches."
- First run: return to Skills with About underneath.

**Errors:** the existing error state and copy move into Matches. "Open earlier results" shows only when an earlier run
exists. `MatchingFragment` is deleted.

### U8. The route is drawn, not assembled
`RouteDecoration` (an `ItemDecoration`) draws all of the route from one `progress` value:
- **Trunk:** the track and the drawn trunk.
- **Branches:** a short spur from the trunk to each card, weight by strength (top 6 dp, strong ≥ 15%: 4 dp, weak: 3 dp,
  `pf_accent`, weak in `pf_mid`), so families read as alternatives, not a sequence.
- **Stops:**
  - origin: 22 dp `pf_ink` with a white 8 dp dot;
  - top: 40 dp ring 6 dp;
  - strong: 32 dp ring 6 dp;
  - weak: 26 dp ring 5 dp `pf_mid`;
  - every stop has a 5 dp halo in `pf_bg`.

The per-item `track`/`trunk`/`stop` views and `STOP_CENTER` arithmetic are deleted. Stops scale through `POP` springs
on float holders. The decoration fires `onStopReached(position)` once per stop as the tip crosses its centre.

### U9. Skills: nothing moves under the thumb
- **Constant-width chips.** Every chip reserves a 16 dp icon slot: "+" (accent) when not picked, a check when picked.
  - The + fades out (`QUICK_EXIT`, 100 ms) and the check pops in (`POP`).
  - The text weight no longer changes.
  - One `SETTLE` spring drives press and release; `pop()` and the `press_scale` animator are both removed from chips.
- **Tray.**
  - Picks appear in pick order (not sorted).
  - The new chip enters at the end (`ENTER` from 16 dp right) and the tray smooth-scrolls to it.
  - A removed chip shrinks to 0.92 and fades (`EFFECT`, 150 ms), then neighbours close the gap (`ChangeBounds` over
    `CLOSE_GAP`, 250 ms).
  - The tray's height is always reserved; when empty it shows "Your picks will appear here" in `pf_muted`.
- **Tabs.**
  - The segment indicator slides on `SLIDE`.
  - The chip grid fades through on a tab change (out over `QUICK_EXIT`, 100 ms; in over `EFFECT`, 150 ms).
  - Tabs get tab semantics ("Languages, tab 1 of 4, 3 picked").
- **Keyboard.** The footer follows the keyboard frame by frame (`WindowInsetsAnimationCompat`) instead of vanishing.
- **Large text.** At font scale 1.3 or more, the step header scrolls away with the chips. Only search and tabs stay
  pinned.

### U10. Small rules everywhere
- **Snackbars replace inline status lines that grow layouts:**
  - "Saved. Find it in Saved, even offline." with Undo;
  - "Removed from Saved." with Undo.
- **Family hero:** the score sits under the name.
- **Gap rows** ("Skills to build next") lose the dashed outline and "+". They get a soft fill and a flag icon until
  they do something (Phase C).
- **Years value is an odometer:**
  - The old value rolls out the opposite way (`EFFECT`, 150 ms).
  - Hold +/- to repeat every 100 ms after 400 ms (`SEGMENT_REPEAT`).
  - +/- disable at 0 and 50.
- **Copy:** `pf_disabled_ink` becomes `#56657A` (4.9:1 on `#E2EAF0`). Every disabled button keeps a visible reason
  line.
- **Numbers that animate** (percentages, years) stay in Space Grotesk, which has `tnum`. The no-op `tnum` on DM Sans
  in `view_segment.xml` is removed.
- **Returning users** stay on the splash until `hasEarlierRun` is known (core-splashscreen), so Welcome never flashes.

### U11. Welcome: six honest routes
- **The map, redrawn on Canvas (`RouteMapView`):** six equal-weight lines from "You" to six family stops.
- **Labels:** real TextViews in a column to the right of the drawing. The lines bend to each label's measured centre,
  so labels can never overlap lines at 200% text.
- **Background:** the square grid becomes a faint "ghost network" of two unlabeled background lines in `pf_grid`.
- **Draw-in:** `PathMeasure`, 120 ms stagger, stops on `POP`.
- **Timing:** the CTA is visible by 900 ms, and any touch completes the intro at once.
- **Step labels** wrap at word boundaries and stack vertically at font scale 1.5 or more.
- **No route is emphasised:** "Data & AI" is no longer the thick line.

### U12. Dependencies (verified against compileSdk 35 / AGP 8.7.3 in `android-motion-tech.md` §3)
- **Bump:** material 1.12.0 → **1.13.0** (spring attrs, `LoadingIndicator`, dynamicanimation 1.1.0), fragment-ktx
  1.8.5 → **1.8.9**, navigation 2.8.4 → **2.8.9**.
- **Add:** `androidx.core:core-splashscreen:1.0.1`, and `testImplementation`
  `org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0`.
- **Do not bump:** core above 1.16, activity 1.11+, AGP, Kotlin or compileSdk before Phase 2.

### U13. Phasing and freeze
| Phase | Window | Content | Rule |
|---|---|---|---|
| A – foundations and honesty | 14–24 Oct | A0–A5 | Fixes jumps and meaning; low visual risk |
| B – signature motion and micro-interactions | 25 Oct–1 Nov | B1–B9 | **Cut line:** B1–B5 must land; B6–B9 may slip to C |
| Freeze | 1 Nov | – | Evaluation build frozen a week before the 2–8 Nov pilot (v2 plan D6). Results presentation must be identical for every participant |
| C – after the evaluation | 16 Nov onward | C1–C8 | Separate plan when started |

### U14. Ownership proposal (needs your OK)
The Project session did the earlier UI pass, and PR #1 and PR #2 touch the same files. To avoid two sessions editing
one layout:
- **Project session:** A5 and B7. Its files: `fragment_skills.xml`, `fragment_about.xml` and `fragment_welcome.xml`
  with the header-scroll logic, `view_segment.xml`, `SegmentedControl.kt`, `pf_disabled_ink` in `colors.xml` (light
  and night), and B7's `RouteMapView.kt`, `WelcomeFragment.kt`, the map drawables and the Welcome strings.
- **This plan's executor:** A0–A4, B1–B6, B8 and B9, including `MainActivity.kt` (A2 holds the splash step) and
  `fragment_family.xml` (B5 holds its live region).
- **Order:** B7 starts after A2 has merged.
- **`strings.xml` is shared:** each side adds only its own keys, appended in its own block.

Each side messages the other before touching a file outside its list. All work rebases on `ui-polish` after PR #1 and
PR #2 merge.

---

## Global Constraints
- **Rules:** Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9 (command line with `JAVA_HOME=~/.jdks/jbr-21.0.11`), compileSdk and
  targetSdk 35, minSdk 24. XML views + ViewBinding, **no Compose**. Package `ke.ac.strathmore.pathfinder`.
- **Colours:** never hardcode a colour. Use the roles: `pf_primary` only for fills, `pf_accent` for text, icons and
  route lines, `pf_on_primary*` on fills. Dark values live in `res/values-night/`.
- **Copy:** sentence case, active voice, no exclamation marks, no "→" in buttons, no all-caps. Strings go in
  `strings.xml`, not Kotlin.
- **Accessibility:**
  - 48 dp touch targets, labelled icon buttons, state never by colour alone.
  - Every motion is gated by `motionEnabled()`, and the reduced-motion path still shows the final state and keeps
    announcements.
  - Animated numbers set their content description to the final value at the start.
- **Durations, curves and springs:** only from `ui/Motion.kt`. No literal durations elsewhere.
- **Animated properties:**
  - Only `alpha`, `translation*`, `scale*`, colour, and canvas drawing.
  - Layout size changes go through `TransitionManager`/`ChangeBounds`, never a per-frame `layoutParams` change.
- **One animation driver per view property.** If a spring owns `scaleX`, no StateListAnimator may also own it.
- **Data rules:**
  - Career labels exactly: `Web Developer`, `Data/AI`, `DevOps/Cloud`, `Systems/Embedded`, `Mobile Developer`,
    `Game/Graphics`.
  - Scores are "how closely your skills resemble developers in each family", never a probability of success.
- **Verification:**
  - Each task is checked on the emulator in light and dark, at 100% and 200% text, and with animations off.
  - Mid-transition frames are captured with `tools/ui_walk.py` (`shot` with a short delay, `backpeek` for back
    previews; `backpeek` has not been run yet, A2 is its first use). Screens go to `docs/ui-review/latest/` (not
    committed).
- **Academic integrity:** each owner must be able to explain their code (ICS 3202 clause 6). Prefer the plain helpers
  here over clever abstractions.
- **Commits:** hand-written style per `~/.claude/CLAUDE.md`, no attribution.

## Review Focus
1. **A user cancels or loses connection mid-matching on their first run.** They must land on Skills with picks
   intact, never on an empty Matches. Pinned by B2 `cancelOnFirstRunReturnsToSkills` and
   `failedFirstRunHidesOpenEarlier`.
2. **The draft profile differs from the run being shown.** The Matches header, "Why it fits you" and the share summary
   must all describe the run's profile, not the draft. Pinned by A4 `headerUsesRunProfileNotDraft`.
3. **A back swipe is started and cancelled on any stacked screen.** Nothing jumps, and the screen springs back. Pinned
   by A2 Step 6 (`backpeek` captures).
4. **"Remove animations" is on.** Every reveal shows its final state at once, counts show final values, and nothing
   waits. Pinned by A1 `motionDisabledMeansNoSpring` and the animations-off pass in every task.
5. **Results with ties or tiny gaps** (top two equal, or all six under 10%). Copy must stay true. Pinned by A3
   `tieIsCloseCallWithZeroPoints` and `allWeakRowsShowLittleOverlap`.

---

## File map
| File | Responsibility |
|---|---|
| `ui/Motion.kt` (create) | Tokens, `CubicBezier`, `Spring`, `motionEnabled()`, `springTo`, `countUp`, `rise` |
| `ui/Haptics.kt` (create) | `Feel` enum, `View.feel()` |
| `ui/Insets.kt` (create) | Per-fragment inset helpers; bottom-nav padding for top-level screens |
| `ui/Ui.kt` (modify) | Keeps `dp`, step header, text helpers; motion helpers move out |
| `MainActivity.kt`, `res/layout/activity_main.xml` (modify) | Nav bar overlays the NavHost and slides; no root padding changes on destination change; splash keep-on-screen |
| `res/navigation/nav_graph.xml` (modify) | No `enterAnim`/`exitAnim`; Matching removed; Profile added; `run` and `editing` args |
| `res/anim/*` (delete) | Replaced by Material transitions |
| `ui/Transitions.kt` (create) | `sharedAxisX()`, `sharedAxisZ()`, `fadeThrough()` fragment helpers |
| `data/ScoreReading.kt`, `data/Calibration.kt` (create) | Lead/close call, band lookup, reason threshold; asset parsing |
| `app/src/main/assets/calibration.json` (generated by ML) | Bands and early-career accuracy for the deployed model |
| `ui/ScoreSheet.kt`, `res/layout/sheet_scores.xml` (create) | "How to read your scores" bottom sheet |
| `data/MatchRunner.kt` (create) | Honest step sequencing with minimum dwell; pure, tested |
| `AppViewModel.kt` (modify) | Uses `MatchRunner`; draft vs run profile; years nullable; `SavedStateHandle` |
| `ui/RouteDecoration.kt`, `ui/RouteGeometry.kt` (create) | Draws trunk, branches and stops; reach detection |
| `ui/MatchesFragment.kt`, `ui/MatchesAdapter.kt`, `res/layout/fragment_matches.xml`, `item_match_*.xml` (modify) | Loading, reveal, shown and failed states; skeleton mode; expand with `ChangeBounds` |
| `ui/MatchingFragment.kt`, `res/layout/fragment_matching.xml` (delete) | Folded into Matches |
| `ui/SkillsFragment.kt`, `res/layout/chip_filter.xml`, `chip_pick.xml`, `fragment_skills.xml`, `ui/SegmentedControl.kt` (from PR #2) (modify) | U9 |
| `ui/AboutFragment.kt`, `res/layout/fragment_about.xml` (modify) | Unset years, odometer, hold-to-repeat, edit mode |
| `ui/FamilyFragment.kt`, `res/layout/fragment_family.xml`, `item_gap.xml` (modify) | Snackbar save, hero layout, caption, entrance, feedback motion |
| `ui/ProfileFragment.kt`, `res/layout/fragment_profile.xml`, `res/menu/bottom_nav.xml` (create/modify) | U6 |
| `ui/SavedFragment.kt`, `res/layout/fragment_saved.xml` (modify) | Banner motion, unsave with undo, study card moves to Profile |
| `ui/RouteMapView.kt`, `res/layout/fragment_welcome.xml`, `ui/WelcomeFragment.kt` (create/modify) | U11 |
| `res/values/colors.xml`, `values-night/colors.xml`, `strings.xml`, `styles.xml` (modify) | Tokens, copy |
| `ml/check_model.py` (modify, ML owner) | `--export-calibration` |
| `docs/DESIGN_SPEC.md`, `CLAUDE.md`, `docs/ROADMAP.md` (modify) | Spec and status kept true |
| `tools/ui_walk.py` (on this branch) | Repeatable screenshot passes and back-gesture captures |

---

## Phase A – foundations and honesty

### Task A0: Rebase, dependencies, motion reference render
**Files:** Modify `app/build.gradle.kts`, `docs/motion-reference/` (render only)
- [ ] **Step 1:** After PR #1 and PR #2 merge, rebase `ui-world-class` on `origin/ui-polish`. Message the Project
  session with the U14 file split.
- [ ] **Step 2:** In `app/build.gradle.kts`, set material `1.13.0`, fragment-ktx `1.8.9` and navigation-fragment-ktx /
  navigation-ui-ktx `2.8.9`. Add `implementation("androidx.core:core-splashscreen:1.0.1")` and
  `testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")`.
- [ ] **Step 3:** Run `./gradlew :app:dependencies --configuration debugRuntimeClasspath`.
  Expected: no `androidx.core:core` above 1.16 and no `androidx.activity:activity` at 1.11 or above.
- [ ] **Step 4:** Run `./gradlew assembleDebug testDebugUnitTest`.
  Expected: BUILD SUCCESSFUL, existing tests pass.
- [ ] **Step 5 (needs your OK: installs FFmpeg).** Run `winget install --id Gyan.FFmpeg -e`, then
  `cd docs/motion-reference && npx --yes hyperframes@0.8.149 render`.
  Expected: `renders/*.mp4`, 30 s. Add `docs/motion-reference/renders/` and `snapshots/` to `.gitignore`.
- [ ] **Step 6:** Commit: "Bump Material, Fragment and Navigation for motion work".

### Task A1: Motion tokens, springs and semantic haptics
**Files:**
- Create `ui/Motion.kt` and `ui/Haptics.kt`.
- Modify `ui/Ui.kt` and every caller of `tick()`, `confirm()`, `pop()`, `rise()`, `EaseOut` and `EaseInOut`.
- Test: `app/src/test/.../ui/MotionTest.kt`, `HapticsTest.kt`.

**Interfaces (Produces):**
- `class CubicBezier(x1: Float, y1: Float, x2: Float, y2: Float) : TimeInterpolator` with
  `fun inverse(y: Float): Float`. `inverse` returns the input fraction t at which the eased output reaches y; it is
  used by the route reach timing.
- `data class Spring(val stiffness: Float, val damping: Float)`.
- `object Motion` holds every U3 token:
  - durations `PRESS`, `EFFECT`, `EXIT`, `ENTER`, `SCREEN`, `TRUNK`, `COUNT`, `STAGGER = 50L`;
  - curves `EMPHASIZED_DECELERATE`, `EMPHASIZED_ACCELERATE`, `STANDARD`, `STANDARD_DECELERATE`;
  - springs `POP`, `SETTLE`, `SLIDE`, `EXPAND`.
- `fun Context.motionEnabled(): Boolean` uses `ValueAnimator.areAnimatorsEnabled()` on API 26+, and the
  `ANIMATOR_DURATION_SCALE` setting below.
- `fun View.springTo(property: DynamicAnimation.ViewProperty, target: Float, spring: Spring)`:
  - keeps one `SpringAnimation` per (view, property) in a view tag and calls `animateToFinalPosition`;
  - with motion off, sets the value directly.
- `fun TextView.countUp(to: Int, suffix: String = "%")`:
  - sets `contentDescription` to the final value first;
  - with motion off, sets the final text at once.
- `fun rise(views: List<View>, startDelay: Long = 0)`: the existing behaviour on tokens; the stagger is capped at 8
  items.
- `enum class Feel { TOGGLE_ON, TOGGLE_OFF, SEGMENT, SEGMENT_REPEAT, CONFIRM, REJECT }`.
- `fun Feel.constant(sdk: Int = Build.VERSION.SDK_INT): Int?` returns null for `REJECT` below API 30.
- `fun View.feel(feel: Feel)`.

- [ ] **Step 1: Failing tests:**
  - `cubicBezierEndpointsAndMonotonic`: 0 → 0, 1 → 1, outputs non-decreasing over 101 samples for all four curves.
  - `inverseRoundTrips`: for y in 0.1..0.9, `getInterpolation(inverse(y))` is within 0.002 of y.
  - `emphasizedDecelerateIsFrontLoaded`: `EMPHASIZED_DECELERATE.getInterpolation(0.25f) > 0.75f`.
  - `motionDisabledMeansNoSpring` (pure helper `shouldAnimate(enabled: Boolean)` used by `springTo`).
  - `feelsMapToCompatConstants`: `TOGGLE_ON` → `HapticFeedbackConstantsCompat.TOGGLE_ON`, and so on.
  - `rejectIsSilentBelow30`: `Feel.REJECT.constant(29) == null`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests "*MotionTest" --tests "*HapticsTest"`.
  Expected: FAIL (unresolved references).
- [ ] **Step 3:** Implement. Replace call sites following U4:
  - chip pick → `TOGGLE_ON`/`TOGGLE_OFF`;
  - segments, radio, years, row toggle → `SEGMENT`;
  - matching done and feedback → `CONFIRM`;
  - save → `TOGGLE_*`.

  Delete `tick()`, `confirm()`, `pop()`, `EaseOut` and `EaseInOut`. Update `press_scale*.xml` to 100 ms in and 180 ms
  out with `@interpolator` resources mirroring `STANDARD`.
- [ ] **Step 4:** Run the tests and `assembleDebug`.
  Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 5:** On the emulator, pick a chip, save a family and finish matching. Feel/hear distinct haptics (emulator
  logcat `HapticFeedback` or a real phone). With animations off, no spring runs.
- [ ] **Step 6:** Commit: "Add motion tokens, springs and semantic haptics".

### Task A2: Transitions without jumps, and predictive back
**Files:**
- Create `ui/Insets.kt` and `ui/Transitions.kt`.
- Modify `MainActivity.kt`, `activity_main.xml`, `nav_graph.xml`, `AndroidManifest.xml`, every fragment's
  `onCreate`/`onViewCreated`, and `FamilyFragment.kt` (status icons).
- Modify `themes.xml` and `values-v31/themes.xml` (splash theme for `core-splashscreen`).
- Delete `res/anim/*.xml`.

**Interfaces (Produces):**
- `fun Fragment.sharedAxisX()`, `fun Fragment.sharedAxisZ()`, `fun Fragment.fadeThrough()`:
  - each sets enter, exit, reenter and return transitions, duration `Motion.SCREEN`;
  - with motion off, sets none.
- `fun View.padForSystemBars(top: Boolean, bottom: Boolean)` uses `OnApplyWindowInsetsListener` on the fragment root.
- `fun Fragment.padForBottomNav()` adds the nav bar's measured height to the root's bottom padding.
- `MainActivity.setNavBarShown(shown: Boolean)`:
  - shows or hides by `translationY` only, `EXIT` to hide and `ENTER` to show;
  - never changes visibility or layout.
- `MainActivity.setStatusIconsLight(light: Boolean)` (renamed `setStatusBarOverHero`).

- [ ] **Step 1:** `activity_main.xml`: a `FrameLayout` with the NavHost `match_parent`, and the nav bar at
  `layout_gravity="bottom"` on top. `MainActivity.applyInsets()` no longer pads the root. It only feeds the nav bar its
  bottom inset. In the same file, call `installSplashScreen()` and `setKeepOnScreenCondition { vm.hasEarlierRun.value
  == null }`, so a returning user goes from the splash straight to Matches and never sees a Welcome frame.
- [ ] **Step 2:** Each fragment root calls `padForSystemBars`:
  - Family: `top = false` (the hero pads itself, as now);
  - Skills: `bottom = true` with the IME.

  Matches and Saved also call `padForBottomNav()` (Profile does too when B8 adds it).
- [ ] **Step 3:** Transitions:
  - Welcome, About, Skills: `sharedAxisX()`.
  - Family: `sharedAxisZ()`.
  - Matches and Saved: `fadeThrough()` (Profile too, from B8).

  Remove every `app:enterAnim`, `exitAnim`, `popEnterAnim` and `popExitAnim` from `nav_graph.xml` and the `anim {}`
  block from `MainActivity`. Add `android:enableOnBackInvokedCallback="true"` to `<application>`.
- [ ] **Step 4:** Destination changes call `setNavBarShown(destination in topLevel)` in place of visibility toggles.
  Family flips status icons to light halfway through its enter transition (`postDelayed(Motion.SCREEN / 2)`), and back
  halfway through its return transition (transition listener).
- [ ] **Step 5:** Build and install. Run `tools/ui_walk.py` with `shot` at 0.1 s after each of:
  - Find my matches → Matches;
  - Explore this route → Family;
  - back;
  - Saved tab.

  Expected: no frame where the outgoing screen changes size or position, and no white icons over a light screen.
  Also capture a returning user's cold start at 0.2 s after launch. Expected: splash or Matches, never Welcome.
  Compare with `docs/ui-review/2026-10-13/screens/05_matches_reveal.png` and `07_family_transition.png`.
- [ ] **Step 6:** Run `python tools/ui_walk.py backpeek 0.3` on About, Skills and Family.
  Expected: `backpeek.png` shows the previous screen behind a scaled current screen, and after release-cancel the screen
  returns to full size. With animations off (`adb shell settings put global animator_duration_scale 0`, and the same
  for `transition_animation_scale`), navigation cuts instantly.
- [ ] **Step 7:** Commit: "Use Material transitions and predictive back without layout jumps".

### Task A3: Scores that explain themselves
**Files:**
- Create `data/Calibration.kt`, `data/ScoreReading.kt`, `ui/ScoreSheet.kt` and `res/layout/sheet_scores.xml`.
- Modify `MatchesAdapter.kt`, `item_match_top.xml`, `FamilyFragment.kt` and `fragment_family.xml`.
- Modify `strings.xml` (all U5 copy).
- ML owner: `ml/check_model.py`, `app/src/main/assets/calibration.json`.
- Tests: `ScoreReadingTest.kt`, `CalibrationTest.kt`.

**Interfaces (Produces):**
- `calibration.json`:
  `{ "model_version": "…", "bands": [ {"min": 80, "max": 100, "top1_correct": 0.93, "n": 812}, … ], "early_career": {"max_years": 2, "top1_correct": 0.56, "n": 117} }`.
  - Bands cover 0–100 with no gaps.
  - The numbers come from the deployed model's held-out test rows (`check_model.py --export-calibration PATH`).
- `class Calibration(json: String)` with `fun band(topScore: Int): Band?` and `val earlyCareer: Band?`.
- `sealed interface Lead { data class Clear(val points: Int, val runnerUp: String) : Lead; data class Close(val points: Int, val runnerUp: String) : Lead; data object Alone : Lead }`.
- `object ScoreReading` with:
  - `fun lead(results: List<Recommendation>): Lead` (Close when the gap is under 10; Alone when there is one result);
  - `fun timesInTen(band: Band): Int` (`round(top1_correct * 10)`);
  - `fun showsReason(score: Int): Boolean` (true when 10 or more).

- [ ] **Step 1 (ML owner, message first):** `check_model.py --export-calibration ../app/src/main/assets/calibration.json`
  writes the bands from the "reading the match %" check already in §4b. Use 5 bands (0–40, 40–60, 60–80, 80–90,
  90–100) and the 0–2 years band. Commit with the model version it describes.
- [ ] **Step 2: Failing tests:**
  - `clearLeadAtTenPoints`: 45 vs 35 → `Clear(10, "Data/AI")`.
  - `closeCallUnderTen`: 41 vs 38 → `Close(3, …)`.
  - `tieIsCloseCallWithZeroPoints`.
  - `allWeakRowsShowLittleOverlap`: every score under 10 → `showsReason` false.
  - `bandLookupCoversEdges`: 0, 40, 59, 60, 100 each find exactly one band.
  - `missingCalibrationFileHidesLine`: an empty or absent asset → `band()` null, no crash.
- [ ] **Step 3:** Run `./gradlew testDebugUnitTest --tests "*ScoreReadingTest" --tests "*CalibrationTest"`.
  Expected: FAIL.
- [ ] **Step 4:** Implement the logic, the top-card lead line (`PF.Small`, `pf_on_primary_soft`) and the text button
  "What does this score mean?". Use `Widget.PF.Button.Text` on primary with `pf_on_primary`, min 48 dp.
- [ ] **Step 5:** Implement the bottom sheet:
  - a `BottomSheetDialogFragment`, `sheet_scores.xml`;
  - headings `PF.Title` with `accessibilityHeading`;
  - text from U5;
  - the calibration sentence and the early-career caveat appear only when their data exists.
- [ ] **Step 6:** Rows under 10% show "Little overlap with your skills yet". Add the Family hero caption.
- [ ] **Step 7:** Check on the emulator. A profile of Python, SQL and PostgreSQL with 2 years shows the caveat. A tie
  shows "Close call". TalkBack reads the sheet headings in order.
- [ ] **Step 8:** Update DESIGN_SPEC › Matches and › Career family. Commit: "Explain match scores where they are read".

### Task A4: Results describe their own run; years start unset
**Files:**
- Create `data/MatchRunner.kt`.
- Modify `AppViewModel.kt`, `data/Models.kt`, `data/Repository.kt` (request mapping), `AboutFragment.kt`,
  `MatchesFragment.kt`, `FamilyFragment.kt` (`bindFits`, `share`) and `strings.xml`.
- Tests: `MatchRunnerTest.kt`, `ProfileStateTest.kt`.

**Interfaces (Produces):**
- `Profile.years` becomes `Int?`. A request with null years is impossible because Continue is gated. `toRequest`
  `requireNotNull`s it with the message "years not chosen".
- `AppViewModel`:
  - `val draft: StateFlow<Profile>` (backed by `SavedStateHandle`);
  - `val runProfile: StateFlow<Profile?>` (the profile of the results on screen, restored from the latest run's
    `profileJson`);
  - `val draftChanged: StateFlow<Boolean>`.
- `class MatchRunner(private val recommend: suspend (Profile) -> RecommendResult, private val save: suspend (Profile, RecommendResult) -> RunEntity, private val minStepMs: Long = 400, private val now: () -> Long)`:
  - `fun run(profile: Profile): Flow<MatchState>`;
  - emits `Running(0)`, `Running(1)`, `Running(2)`, `Done`, or `Failed`;
  - a step that finished faster than `minStepMs` is held to `minStepMs`;
  - there is no wait after `Done`.

- [ ] **Step 1: Failing tests:**
  - `MatchRunnerTest.emitsStepsInOrderWithRealWork`, with a fake `recommend` that delays 1,000 ms and virtual time in
    `runTest`: `Running(1)` lasts 1,000 ms, not 1,400.
  - `fastStepsHeldToMinimum`: an instant `recommend` → `Running(1)` lasts 400 ms.
  - `noWaitAfterDone`.
  - `failureEmitsFailedAndKeepsProfile`.
  - `ProfileStateTest.headerUsesRunProfileNotDraft`: change `draft.skills` after a run → the header builder uses the
    run profile.
  - `draftChangedFlagsDifference`.
  - `yearsStartUnset`: a fresh VM state → `draft.years == null` and Continue disabled.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3:** Implement. Remove `delay(600)` and `delay(500)`.
  About shows "–" until chosen:
  - no preset chip selected;
  - "–" disabled;
  - the first "+" sets 1.

  The hint becomes "Choose your education level and years of coding to continue".
  Use the run profile in:
  - the Matches subtitle;
  - "Why it fits you";
  - the share summary.

  Write one subtitle phrase per education option instead of lower-casing labels:
  "a bachelor's degree", "some university study", "a diploma", "a master's degree or higher", "secondary school",
  "your education".
- [ ] **Step 4:** Run the tests and `assembleDebug`. Expected: PASS.
- [ ] **Step 5:** Commit: "Keep results tied to their run and start years unset".

### Task A5: Large text and accessibility floor (Project session, per U14)
**Files:**
- Modify `fragment_skills.xml` (header into the scrolling content at scale ≥ 1.3 via a `values-*` bool or a code
  check), `fragment_about.xml` and `fragment_welcome.xml` (step labels).
- Modify `colors.xml` and `values-night/colors.xml` (`pf_disabled_ink` `#56657A`; check the night value at 4.5:1 or
  better), `view_segment.xml` (drop `tnum`) and `SegmentedControl.kt` (tab semantics).
- The Matching step states move to B2 and the Family live region to B5, so each file has one owner.

- [ ] **Step 1:** Run `adb shell settings put system font_scale 2.0`. Capture Skills, About and Welcome.
  Expected now: as in `32_fs2_skills.png` and `30_fs2_welcome_bottom.png`.
- [ ] **Step 2:** Implement:
  - At scale ≥ 1.3 the Skills step header scrolls with the chips; search and tabs stay pinned.
  - About's header scrolls.
  - Welcome step labels wrap at word boundaries (`breakStrategy="balanced"`, no fixed width) and stack vertically at
    ≥ 1.5.
- [ ] **Step 3:** TalkBack: tabs read "Languages, tab 1 of 4, 3 picked".
- [ ] **Step 4:** Recapture at 2.0 and on a 360 × 780 dp emulator profile if one is available.
  Expected: at least 3 chip rows visible on Skills; no clipped words.
  Restore with `font_scale 1.0`.
- [ ] **Step 5:** Commit: "Keep large text usable on Skills, About and Welcome".

---

## Phase B – signature motion and micro-interactions

### Task B1: RouteDecoration with branches and line-synced stops
**Files:**
- Create `ui/RouteDecoration.kt` and `ui/RouteGeometry.kt`.
- Modify `MatchesAdapter.kt` (drop `track`/`trunk`/`stop` binding and `STOP_CENTER`), `item_match_origin.xml`,
  `item_match_top.xml` and `item_match_other.xml` (remove those views; keep the 44 dp left column as padding).
- Test: `RouteGeometryTest.kt`.

**Interfaces (Produces):**
- `enum class Strength { ORIGIN, TOP, STRONG, WEAK }`.
- `data class Stop(val position: Int, val centerY: Float, val strength: Strength)`.
- `object RouteGeometry` with:
  - `fun tipY(originY: Float, endY: Float, progress: Float): Float`;
  - `fun newlyReached(previousTip: Float, tip: Float, stops: List<Stop>): List<Int>` (positions whose centre lies in
    `(previousTip, tip]`);
  - `fun strengthFor(score: Int, isTop: Boolean): Strength` (STRONG when ≥ 15).
- `class RouteDecoration(context: Context, private val strengthAt: (position: Int) -> Strength?)`:
  - `RecyclerView.ItemDecoration`;
  - `var progress: Float` (0..1, invalidates);
  - `var onStopReached: ((Int) -> Unit)?`;
  - `fun popStop(position: Int)` (runs a `POP` spring on that stop's scale);
  - `fun setExpanded(position: Int?)` (`EXPAND` spring to 1.15× for that stop);
  - `var skeleton: Boolean` (draws track and stops in `pf_soft` only).

- [ ] **Step 1: Failing tests:**
  - `tipMovesFromOriginToEnd`.
  - `stopReachedExactlyOnceAcrossFrames`: 60 progress steps → each stop reported once.
  - `stopsReachedInOrder`.
  - `strengthThresholdAt15`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests "*RouteGeometryTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement drawing per U8 with paints built once, colours from `pf_accent`, `pf_mid`, `pf_soft`,
  `pf_ink` and `pf_bg` (night values apply). In `onDraw`:
  - read child positions;
  - draw the track;
  - draw the trunk up to `tipY`;
  - draw branch spurs for reached stops;
  - draw stops scaled by their spring value.
- [ ] **Step 4:** Run the tests and `assembleDebug`. Compare the static Matches against `05_matches.png`. Expected:
  same layout, plus spurs.
- [ ] **Step 5:** Commit: "Draw the route with an item decoration".

### Task B2: Matching becomes the loading state of Matches ("the route draws itself")
**Files:**
- Modify `MatchesFragment.kt`, `fragment_matches.xml` (add the step header include, the progress card, the error
  group and the Cancel pill), `MatchesAdapter.kt` (skeleton mode), `nav_graph.xml` (global action `runMatching` to
  Matches with `popUpTo nav_graph inclusive`, arg `run: boolean`), `SkillsFragment.kt` (calls it; B8 adds the
  Profile call), `AppViewModel.kt` (uses `MatchRunner`) and `strings.xml`.
- Delete `MatchingFragment.kt` and `fragment_matching.xml`.
- Test: extend `MatchRunnerTest.kt`, add `MatchesStateTest.kt` (pure state reducer).

**Interfaces (Consumes):** A1 tokens, A2 `setNavBarShown`, A4 `MatchRunner`, B1 `RouteDecoration`.

**Interfaces (Produces):**
- `sealed interface MatchesUi { data class Loading(val step: Int) : MatchesUi; data object Revealing : MatchesUi; data object Shown : MatchesUi; data class Failed(val hasEarlier: Boolean) : MatchesUi; data object Empty : MatchesUi }`.
- `fun reduce(state: MatchState, hasEarlier: Boolean, revealed: Boolean): MatchesUi` (pure).
- `fun onCancel(hasEarlier: Boolean): CancelAction` (`ShowEarlier | BackToSkills`).

- [ ] **Step 1: Failing tests:**
  - `doneBeforeRevealIsRevealing`.
  - `doneAfterRevealIsShown` (no replay on tab return).
  - `failedFirstRunHidesOpenEarlier`.
  - `cancelOnFirstRunReturnsToSkills`.
  - `cancelWithEarlierShowsEarlier`.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Loading UI.**
  - The step header shows step 3 of 3 and the title "Mapping your routes".
  - The progress card shows the three steps, with icons switched by `step`; a done icon pops on `POP`. TalkBack reads
    each step's state: "Reading your profile, done" / "…, in progress" / "…, waiting".
  - The footnote reads "Compared against %1$s developer profiles" (from `catalog.trainRows`).
  - The list is in skeleton mode: real row geometry with grey bars, alpha pulse 1,200 ms, stopped in `onStop`.
  - Nav bar hidden; Cancel pill. System back acts as Cancel through an `OnBackPressedCallback` enabled only while
    loading.
- [ ] **Step 4: Reveal** (match motion reference scene 1, 2.1–4.5 s):
  - `CONFIRM`.
  - The old header and card exit (`EXIT`, y −16 dp). "Your matches" and the subtitle enter (`ENTER`, delay 150 ms).
  - The list moves up by FLIP: record its top, hide the card, set `translationY = oldTop - newTop`, then animate to 0
    (500 ms `EMPHASIZED_DECELERATE`).
  - Then a `ValueAnimator` 0→1 over `TRUNK` with `EMPHASIZED_DECELERATE` drives `decoration.progress`.
  - In `onStopReached(pos)`:
    - `popStop(pos)`;
    - that row's skeleton bars fade (100 ms) and its content enters (alpha, translationX 8 dp → 0, 280 ms);
    - its % calls `countUp`.
  - At the third stop reached, `setNavBarShown(true)`.
  - The note fades last.
  - With motion off: final state at once, the confirm haptic still fires, and live region "Your map is ready" is
    announced.
- [ ] **Step 5: Failed state.** Keep the existing error copy and icon. Hide "Open earlier results" when
  `hasEarlier == false`. `REJECT` haptic on API 30+.
- [ ] **Step 6:** Run the tests and `assembleDebug`. On the emulator, capture at 0.3, 0.6, 1.0 and 1.6 s after
  Find my matches. Compare with the motion reference snapshots (`npx hyperframes snapshot --at 1,2.75,3.3`).
  Expected:
  - no empty screen;
  - no extra tap;
  - stops appear exactly when the line reaches them;
  - the nav bar arrives after the route.
- [ ] **Step 7:** Airplane mode: Failed state; Try again works; earlier results open (returning user).
- [ ] **Step 8:** Update DESIGN_SPEC › Matching (now a state of Matches) and › Matches. Commit: "Turn matching into the
  first moment of the route".

### Task B3: Skills micro-interactions
**Files:** Modify `SkillsFragment.kt`, `chip_filter.xml`, `chip_pick.xml`, `fragment_skills.xml`,
`SegmentedControl.kt` (PR #2), `styles.xml` (`Widget.PF.Chip`: no `checkedIcon` swap, no StateListAnimator) and
`strings.xml`.

**Interfaces (Consumes):** A1 `springTo`, `Feel`, tokens.

- [ ] **Step 1:** Chips per U9:
  - a 16 dp start icon slot always present ("+" `ic_plus` in `pf_accent`, the check `ic_check_white` when checked);
  - constant `TextAppearance.PF.Label` weight;
  - the press scale through `springTo(SCALE_X/Y, 0.96 → 1, SETTLE)` from a touch listener;
  - picking runs: + out (`QUICK_EXIT`, 100 ms), check in on `POP` from 0.6, fill colour `EFFECT`, `TOGGLE_ON`.
- [ ] **Step 2:** Tray per U9:
  - pick order from `vm.draft.skills` (a `LinkedHashSet`);
  - reserved height and placeholder string `skills_tray_empty`;
  - a new chip enters from 16 dp right (`ENTER`) and `picksScroll.smoothScrollTo(end)`;
  - removal shrinks to 0.92 + fade (`EFFECT`, 150 ms), then `TransitionManager.beginDelayedTransition(picks,
    ChangeBounds().setDuration(Motion.CLOSE_GAP))` (250 ms);
  - `TOGGLE_OFF`.
- [ ] **Step 3:** Tabs:
  - the indicator view inside `SegmentedControl` slides with `springTo(TRANSLATION_X, …, SLIDE)`;
  - the grid fades through (out over `QUICK_EXIT`, 100 ms; in over `EFFECT`, 150 ms);
  - the "n picked" text cross-fades;
  - `SEGMENT` haptic.
- [ ] **Step 4:** Keyboard:
  - `ViewCompat.setWindowInsetsAnimationCallback(footer, …)` translates the footer with the IME each frame;
  - the footer hides only when the IME is fully shown (as today), by alpha over `EXIT`, never in one frame.
- [ ] **Step 5:** The button wakes at 3 picks:
  - background and text colour animate over `EFFECT`, plus a `springTo(SCALE, 0.98 → 1, SETTLE)`;
  - the hint cross-fades;
  - the reverse at 2 picks.
- [ ] **Step 6:** Capture before and after picking Python at 0.05 s and 0.4 s.
  Expected: no chip moves; tray chip enters at the end. Compare with motion reference scene 2 (8.7–12.6 s). Check with
  animations off and at 200% text.
- [ ] **Step 7:** Commit: "Keep skill chips still and animate the picks tray".

### Task B4: Matches rows expand smoothly and remember
**Files:** Modify `MatchesAdapter.kt`, `MatchesFragment.kt`, `item_match_other.xml` ("You already have" / "Worth
adding" as `chip_static` chips: green for have, `pf_soft` for add) and `AppViewModel.kt` (`expandedFamily:
MutableStateFlow<String?>` in `SavedStateHandle`).
- [ ] **Step 1:** Set `list.itemAnimator = null` for toggles. Before the payload notify, call
  `TransitionManager.beginDelayedTransition(list, AutoTransition().setDuration(300).setInterpolator(Motion.EMPHASIZED_DECELERATE))`.
  - The previous row closes at the same time.
  - Details children rise 8 dp, 30 ms stagger.
  - The chevron rotates over `EFFECT`.
  - `decoration.setExpanded(pos)`.
  - `SEGMENT` haptic.
- [ ] **Step 2:** The expanded state survives Family → back and process death.
- [ ] **Step 3:** Capture at 0.05, 0.15 and 0.35 s after tapping Data & AI. Expected: no frame where the next card
  overlaps the opening content. Animations off: instant.
- [ ] **Step 4:** Commit: "Animate match rows open and keep them open".

### Task B5: Career family – save, hero, entrance, feedback
**Files:** Modify `FamilyFragment.kt`, `fragment_family.xml`, `item_gap.xml`, `strings.xml` and `SavedFragment.kt`
(unsave with undo).
- [ ] **Step 1:** Save:
  - the icon swaps with check-style `POP` from 0.6;
  - the label cross-fades;
  - the button colours run over `EFFECT`;
  - `TOGGLE_ON`/`TOGGLE_OFF`;
  - a `Snackbar` with action "Undo" (strings `saved_snack` "Saved. Find it in Saved, even offline.", `removed_snack`
    "Removed from Saved.");
  - delete the `saved_status` line.

  The snackbar is anchored above the gesture area, with text `pf_on_primary` on the `pf_banner` background.
- [ ] **Step 2:** The hero puts the score under the name (`PF.Number` 40 sp) with the caption. The name stays at most
  two lines at 100% text for all six families.
- [ ] **Step 3:** Sections rise once on first entry (`rise`, 50 ms stagger, at most 8). No replay on return.
- [ ] **Step 4:** Gap rows get a soft fill (`bg_soft`), no outline, no "+", and a small `ic_flag` in `pf_accent`.
  They are not clickable (U10).
- [ ] **Step 5:** Feedback:
  - the chosen button fills over `EFFECT` while the other fades over `EXIT`;
  - reasons enter with `ChangeBounds` 300 ms and a 30 ms stagger;
  - thanks cross-fades;
  - `CONFIRM` on Yes and on a reason;
  - only the status text is a live region, so the card no longer re-reads itself (`fragment_family.xml`).
- [ ] **Step 6:** Saved list rows get an overflow "Remove from Saved" with the same Undo snackbar.
- [ ] **Step 7:** Capture the save at 0.05 and 0.4 s. Expected: the hero height is unchanged (compare
  `09_saved_state.png`). Compare with motion reference scene 4.
- [ ] **Step 8:** Commit: "Confirm saves with a snackbar and keep the hero still".

### Task B6: About – years odometer and hold to repeat
**Files:** Modify `AboutFragment.kt`, `fragment_about.xml` (an outgoing duplicate `TextView` for the roll) and
`strings.xml`.
- [ ] **Step 1:** The value rolls:
  - the new value enters from the direction of change (12 dp, `ENTER` 200 ms);
  - the old value leaves the opposite way (`EFFECT`, 150 ms);
  - a quick pick counts to its value over 250 ms.
- [ ] **Step 2:** Hold +/-: repeat every 100 ms after 400 ms with `SEGMENT_REPEAT`. Bounds 0 and 50 disable the button
  (no buzz).
- [ ] **Step 3:** The education choice fills its row over `EFFECT`, the check pops on `POP`, and `SEGMENT` fires.
- [ ] **Step 4:** Check with animations off and at 200%. Commit: "Roll the years value and allow press and hold".

### Task B7: Welcome – six honest routes (Project session, per U14)
**Files:**
- Create `ui/RouteMapView.kt`.
- Modify `fragment_welcome.xml` (labels as a TextView column), `WelcomeFragment.kt` and `strings.xml` (move the
  hardcoded map labels).
- Delete `avd_route_map.xml`, `route_map*.xml` and `bg_map_grid.xml`.
- Does not touch `MainActivity.kt` (the splash step is in A2). Start after A2 has merged.

- [ ] **Step 1:** `RouteMapView` draws six lines from "You" to six stops.
  - Each line bends (45°, transit style) to the measured vertical centre of its label `TextView`.
  - Two ghost lines in `pf_grid` sit behind.
  - All six lines are the same weight in `pf_accent`.
- [ ] **Step 2:** Draw-in:
  - `PathMeasure` segments, 600 ms each, 120 ms stagger, `EMPHASIZED_DECELERATE`;
  - stops on `POP`;
  - labels fade as their line arrives;
  - CTA and note visible by 900 ms;
  - a touch anywhere completes everything.
- [ ] **Step 3:** At font scale 2.0, labels never overlap lines or leave the card (the column grows; lines follow).
- [ ] **Step 4:** Commit: "Draw six equal routes on Welcome".

### Task B8: Profile is a real screen
**Files:**
- Create `ui/ProfileFragment.kt` and `fragment_profile.xml`.
- Modify `res/menu/bottom_nav.xml`, `nav_graph.xml` (profileFragment; About/Skills arg `editing: boolean`),
  `AboutFragment.kt` and `SkillsFragment.kt` (editing mode: the button reads "Done" and calls `navigateUp`),
  `MatchesFragment.kt` (changed-answers banner), `SavedFragment.kt` and `fragment_saved.xml` (study card moves out) and
  `strings.xml`.

**Interfaces (Consumes):** A4 `draft`, `runProfile`, `draftChanged`; B2 global action `runMatching`.

- [ ] **Step 1:** Layout:
  - title "Your profile";
  - body "PathFinder matches you on these answers.";
  - three rows (Education, Years of coding, Skills with up to 12 chips and "+N more"), each with a "Change" text
    button;
  - "Update my matches" (primary, enabled when online and `draftChanged`, otherwise the reason line "Your matches
    already use these answers" or "Available again when you're online");
  - the study card (moved, unchanged behaviour).
- [ ] **Step 2:** Matches shows the banner "Your answers changed since these matches." with "Update my matches" when
  `draftChanged`.
- [ ] **Step 3:** Check Profile → Change skills → Done → Profile → Update my matches → reveal. Back from Profile goes
  to Matches (top level).
- [ ] **Step 4:** Update DESIGN_SPEC › Navigation and add › Profile. Commit: "Make Profile a place".

### Task B9: Saved, offline and freeze checks
**Files:** Modify `SavedFragment.kt`, `fragment_saved.xml`, `docs/DESIGN_SPEC.md` (Motion section rewritten from U2–U4),
`CLAUDE.md` (current state) and `docs/ROADMAP.md`.
- [ ] **Step 1:** The offline banner slides down (`ENTER`) and up (`EXIT`). "Update my skills" cross-fades between
  enabled and disabled with its reason line. Offline Matches shows "Results from %1$s" under the subtitle.
- [ ] **Step 2: Full matrix on the emulator, and on one real mid-range phone if available.**
  - Every screen in light and dark, at 100%, 130% and 200%, and with animations off.
  - Predictive back on About, Skills, Family and Profile.
  - The first-run, returning-user, offline and error paths.
  - `adb shell dumpsys gfxinfo ke.ac.strathmore.pathfinder framestats` during the Matches reveal and Skills picking on
    the phone.
  Expected: no janky frames above 5% (report the number and which device produced it).
- [ ] **Step 3:** Side by side with the rendered motion reference. Note every deviation and fix it or record why.
- [ ] **Step 4:** Freeze: tag `phase2-ui-freeze`, message the team and the Project session, and update ROADMAP.
  Commit: "Record the Phase 2 UI freeze".

---

## Phase C – after the evaluation (outline; a separate plan when started)
- **C1. Container transform from the closest-match card to the Career family hero.**
  - Uses a custom `OnBackPressedCallback` progress so the page shrinks with the thumb and folds into its card on
    release.
  - Matches motion reference scenes 3 and 5.
  - Needs care with postponed return and the edge-to-edge hero (`android-motion-tech.md` §c).
- **C2. "Your skills vs developers in this family".** The ML side exports per-family skill prevalence to an asset; the
  expanded row and Family show the share of that family's developers using each skill, marking the ones you have
  (O*NET overlay, LinkedIn overlap).
- **C3. Learning / Done / Skip on "Skills to build next"** (Room v3), with free-first resources and a roadmap.sh link
  per family. Prefer Kenyan programmes (Ajira Digital, Google Digital Skills for Africa, Generation Kenya). Label links
  that need data.
- **C4. Compare two families:** two routes from "You", with a shared stretch for shared skills.
- **C5. Share as an image card** (route map, top three, date, made on the phone) alongside the text summary.
- **C6. Saved:**
  - open a past run;
  - the timeline replays rank changes (a stop slides to its new rank, 400 ms emphasized).
- **C7. Evaluate on a branch:** Material 1.14 with `Theme.Material3Expressive`, `LoadingIndicator` for slow API calls,
  and button groups for the feedback pair.
- **C8. Baseline profile and startup measurement on a real phone.** The emulator showed a 12 s cold start under host
  memory pressure, which is not representative.
- **Team decisions, not engineering:**
  - live "common among mobile developers" hints during Skills (they could prime answers and bias the study);
  - a beginner path below 3 skills (needs an ML check);
  - links to Kenyan job listings (outside PROJECT_CONTEXT §6 scope today).

## Not in this plan
- Changes to the model, the API or study sync (v2 plan), except A3 Step 1's calibration export.
- Tablet and landscape layouts (navigation rail). Phones are the target.
- Any new input the model has no column for (non-negotiable 3).
