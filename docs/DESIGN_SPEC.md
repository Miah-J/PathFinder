# Draft 3 "route map" – UI/UX specification

Source of truth for the look: `docs/design-reference/Route*.dc.html` (the final, polished Draft 3 artboards exported from the
HTML design prototype). Those files use a canvas runtime (`support.js`, `<x-dc>`, `{{bindings}}`) that is not included –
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
| disabled / disabled-ink | #E2EAF0 / #56657A | disabled buttons (ink 4.9:1 on the fill; dark #1B2D3C / #8497A6, 4.7:1) |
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
- A family name never splits inside a word (no hyphenation). It may shrink to fit its longest word, never below
  22sp (13sp in a Matches row). On Matches, if that still won't fit beside the score (large text, a narrow phone),
  the score moves under the name, as on the Career family hero.
- A family name never starts a line with "&": wherever a name is set (Matches cards and rows, the Career family hero,
  the earlier-run sheet, sentences such as "12 points ahead of Data & AI"), `inlineName` joins the "&" to the word
  before it with a no-break space. The space after it still breaks, so at 200% "Data & AI" wraps as "Data &" / "AI"
  and "Systems & embedded" as "Systems &" / "embedded". The fit measures "Data &" as one piece (`words` in
  `ui/TextFit.kt`), so the joined pair is never wider than its line. TalkBack reads the no-break space as a space.

## Shape, spacing, touch
- Radii: buttons 16, panels 20, rows 16, segmented 14/11, chips pill, hero card 28.
- Gutter 24; section rhythm 16/24/28/32; 4/8 spacing grid.
- Touch targets ≥ 48dp (44px on web canvas). Icon buttons always have content descriptions.

## Motion
Motion explains what changed and where things went; it never decorates. One moment per app is the focal one, "the route
draws itself" when matches arrive (see 5. Matches). Everything else is quiet feedback: one spring per moving property,
exits faster than entrances, reserved space and snackbars instead of layouts that grow, and only transform, alpha,
colour and canvas drawing on hot paths. Every value below is read from `ui/Motion.kt`, where durations, curves and
springs are defined. The exceptions are in XML. The three selector fades (`bg_option`, `bg_segment_item`, `radio_pf`,
150 ms) mirror `EFFECT` and are set from it in code, and switched off when animations are removed
(`Context.gateSelectorFades`). The two press animators follow the system animator scale.

### Tokens (`ui/Motion.kt`, `object Motion`)
| Token | Value | Use |
|---|---|---|
| `PRESS` | 100 ms | Finger down on anything tappable. Not used in code yet; the XML `press_scale` animators use the same 100 ms |
| `EFFECT` | 150 ms | Colour, fill and label cross-fades; never overshoots |
| `EXIT` | 200 ms | Anything leaving; faster than `ENTER` |
| `ENTER` | 300 ms | Anything arriving |
| `SCREEN` | 300 ms | Shared axis and fade through between screens |
| `TRUNK` | 900 ms | The Matches route line growing |
| `ROUTE_DRAW` | 600 ms | One Welcome route drawing out from "You" |
| `ROUTE_STAGGER` | 120 ms | Gap between Welcome routes setting off |
| `SPLASH_FADE` | 200 ms | The system splash fading out; Welcome's intro starts once it has gone |
| `WELCOME_CTA_BY` | 900 ms | Welcome's button and note are fully in by this long after the splash |
| `COUNT` | 600 ms | A percentage counting up (`TextView.countUp`): each Matches row's score as the row arrives |
| `STAGGER` | 50 ms | Gap between neighbours arriving one after another |
| `MAX_STAGGERED` | 8 | Only this many neighbours are staggered; later ones arrive with the last |
| `STAGGER_DETAIL` | 30 ms | Gap between small details arriving inside an opening row or card |
| `QUICK_EXIT` | 100 ms | Something leaving so its replacement can take the same place (a chip's plus before its check, a hint, a tab's chips) |
| `CLOSE_GAP` | 250 ms | Neighbours closing the gap a removed pick leaves |
| `PRESSED_SCALE` | 0.97 | Scale of a control while a finger is on it (skill chips and Save use 0.96) |
| `PULSE` | 1200 ms | One breath of the loading skeleton, out and back in |
| `ROUTE_SETTLE` | 500 ms | Matching handing over to results: the skeleton route sliding up into the results' place |
| `HEADER_HANDOVER` | 150 ms | "Your matches" arrives this long after the loading header starts to leave |
| `TRUNK_DELAY` | 350 ms | The trunk starts to grow once the old header has gone and the route has mostly settled |

Curves (cubic Bezier, the same maths as CSS `cubic-bezier()`): `EMPHASIZED_DECELERATE` (0.05, 0.7, 0.1, 1) for
arrivals, `EMPHASIZED_ACCELERATE` (0.3, 0, 0.8, 0.15) for exits, `STANDARD` (0.2, 0, 0, 1) for fades and colour,
`STANDARD_DECELERATE` (0, 0, 0, 1) for counts.

Springs (`Spring(stiffness, damping ratio)`, run through `View.springTo`, which keeps one spring per view property, so
a second call mid-flight redirects it and keeps its speed):
| Spring | Stiffness / damping | Use |
|---|---|---|
| `POP` | 800 / 0.6 | Stops, check icons, the bookmark; overshoots and rings |
| `SETTLE` | 700 / 0.9 | Chips and buttons on press and release, a button waking up |
| `SLIDE` | 1400 / 0.9 | The segment indicator |
| `EXPAND` | 380 / 0.8 | An expanded row's stop growing |

Value stepper (years), the last block in `object Motion`:
| Token | Value | Use |
|---|---|---|
| `VALUE_IN` | 200 ms | A new value rolling in |
| `VALUE_COUNT` | 250 ms | A quick pick counting to its value |
| `HOLD_DELAY` | 400 ms | How long +/- is held before it repeats |
| `HOLD_REPEAT` | 100 ms | Gap between repeats while +/- is held |

Press feedback: "Find my matches" springs to `PRESSED_SCALE` on `SETTLE` while a finger is down
(`View.springOnPress`). Save on Career family has its own `SETTLE` spring to 0.96, and skill chips follow their pressed
state on the same spring to 0.96, so a scroll that starts on a chip never squeezes it. Other buttons keep the XML
`press_scale` animator (0.97 over 100 ms, back over 180 ms) or `press_scale_soft` (0.985). A view's scale is only ever
driven by one of these.

### Remove animations
`Context.motionEnabled()` (`ui/Motion.kt`) is false when the system "Remove animations" setting is on or the phone is
saving battery (`ValueAnimator.areAnimatorsEnabled()` on API 26 and later, the animator duration scale below that).
Every motion in the app checks it. When it is false, screens cut without transitions, springs set their target at once,
counts and cross-fades show the final text, Welcome and Matches appear finished, and the XML selector fades (education
rows, their radio check, the segment tabs' pressed tint) switch at once. Haptics and live-region announcements stay.
The XML press animators follow the system animator scale instead.

### Haptics (`ui/Haptics.kt`)
Call sites say what happened (`View.feel(Feel)`), not which vibration to play. AndroidX picks the closest effect on
older phones (down to API 24, no permission). The system's touch feedback setting still applies, and haptics don't
depend on `motionEnabled()`. There is no haptic on navigation, the bottom bar, Continue or share.
| Feel | Constant | Where it fires |
|---|---|---|
| `TOGGLE_ON` | `TOGGLE_ON` | A skill chip picked; a family saved; Undo putting a saved family back |
| `TOGGLE_OFF` | `TOGGLE_OFF` | A skill chip unpicked or removed from the tray; a family unsaved or removed from Saved; Undo of a save |
| `SEGMENT` | `SEGMENT_TICK` | A Skills tab, "Show all" or "Show fewer"; an education level; years +/- tapped or a quick pick; a Matches row opening or closing; "Not really" on Career family; Profile's "+N more" / "Show fewer"; Saved's "Show all N runs" / "Show fewer runs" |
| `SEGMENT_REPEAT` | `SEGMENT_FREQUENT_TICK` | Each repeat while years +/- is held |
| `CONFIRM` | `CONFIRM` | Results ready; feedback recorded ("Yes, it fits" or a reason on Career family) |
| `REJECT` | `REJECT` (silent below API 30, where the stand-in is a long buzz) | A failed match, as the error state shows |

### Screen by screen (what shipped)
**Between screens.** Each screen sets its own Material transition (`ui/Transitions.kt`), all over `SCREEN` on the
theme's emphasized easing: shared axis X through onboarding (Welcome, About, Skills), shared axis Z into Career family, and
fade through into Matches and between Matches and Saved. The transitions can be
scrubbed (AndroidX Transition 1.5.1, pinned because 1.5.0 froze back-key pops), so with `enableOnBackInvokedCallback` a
predictive back swipe previews the screen behind, follows the finger and puts everything back if released early. No app
code handles back. Welcome opens on every start; the splash stays until the app knows whether an earlier run exists, so
Welcome's first frame already shows the right button. The bottom bar slides up over `ENTER`
(`EMPHASIZED_DECELERATE`) on Matches and Saved and down over `EXIT` (`EMPHASIZED_ACCELERATE`) elsewhere. It never
animates on the first frame, and while hidden TalkBack and focus skip it. On Career family the status bar icons turn
white halfway through the entering transition (a `SCREEN / 2` animator, so it follows the system animation speed) and
dark as the way back starts.

**Welcome.** The intro waits until the window has focus (the splash letting go; after 6 s it gives up and shows
everything). After `SPLASH_FADE`, the six routes draw out from "You" top to bottom, each over `ROUTE_DRAW` on
`EMPHASIZED_DECELERATE`, `ROUTE_STAGGER` apart. As a line arrives, its stop pops from 0.4 on `POP` and its label fades
in over `EFFECT`. The three steps rise 8 dp (`ENTER`, 50 ms apart) from 500 ms after focus, and the button and note rise 10 dp
from 750 ms, so both are in by `WELCOME_CTA_BY` after the splash; the last route finishes about 1.4 s after focus. The logo, title and
body never move. The intro plays once per launch (not on the way back from About, not after the view is rebuilt), and
the first touch anywhere finishes it at once without being swallowed. With TalkBack's explore by touch on it doesn't
play at all: hover events never reach the touch that ends it, and a button at alpha 0 can't be found.

**About.** Years start as a dash. Tapping + or - rolls the old value out 12 dp the opposite way over `EFFECT`
(`EMPHASIZED_ACCELERATE`) while the new one rolls in from the direction of change over `VALUE_IN`
(`EMPHASIZED_DECELERATE`). When the number gets wider or narrower (9 to 10), the unit glides to its new place, keeping
pace with whichever number is wider. A quick pick counts from the number on screen to its value over `VALUE_COUNT`
(`STANDARD_DECELERATE`), and the unit's plural agrees with each number shown. Holding + or - repeats every
`HOLD_REPEAT` after `HOLD_DELAY` (`SEGMENT_REPEAT` each time). It stops at 0 and 50 (the button disables, with no
buzz), when the finger slides off, or when the screen goes, and the release that ends a hold adds no step. While a
roll, count or hold runs the readout's live region is off; once nothing moves it reads the final value once. Choosing
an education level fills the row and fades the radio check over `EFFECT` (selector fades, off with animations) and
pops the check from 0.6 on `POP` around its own centre, so the row's text never moves.

**Skills.** Every chip keeps one width: a 16 dp slot holds a plus or a check. Picking shrinks the plus to 0.6 and fades
it over `QUICK_EXIT`, pops the check in from 0.6 on `POP`, and blends the fill and text colour over `EFFECT`.
Unpicking reverses it, with the plus coming back over `EFFECT`. Chips squeeze to 0.96 on `SETTLE` while pressed. The
picks tray keeps pick order. A new pick slides in 16 dp from the right over `ENTER` and the tray scrolls to it. A removed
pick shrinks to 0.92 and fades over `EFFECT`, then its neighbours close the gap over `CLOSE_GAP`. The tray's height is
always reserved, and "Your picks will appear here" fades out over `QUICK_EXIT` at the first pick and back over `EFFECT`
when the last one goes. The segment indicator slides on `SLIDE`. On a tab change the chip grid fades out over
`QUICK_EXIT` and back in over `EFFECT`. A tab's "n picked" count cross-fades, and the line itself appears or goes with
a bounds change over `EFFECT`. Hints change by cross-fade (out over `QUICK_EXIT`, in over `EFFECT`). The footer follows
the keyboard frame by frame (Android 11 and later), fades out over `EXIT` once the keyboard is open, and back over
`ENTER` as it closes. "Find my matches" blends its colours over `EFFECT` as it enables or disables, and wakes from 0.98
on `SETTLE` at the third pick. "Show all" and "Show fewer" add or remove only the chips past the cut, without
animation.

**Matches.** "Find my matches" opens Matches in its loading state (4. Matching): the step header and the three-step
card over a skeleton of the route with the real rows' shape, its bars breathing between full and 0.45 alpha, one breath
per `PULSE`. Each step's check pops from 0.4 on `POP` as the step completes. When the run is saved (`CONFIRM`),
matching hands over to the results in one move. The loading header rises 16 dp and fades over `EXIT`
(`EMPHASIZED_ACCELERATE`) while the route slides up into its new place over `ROUTE_SETTLE` (`EMPHASIZED_DECELERATE`).
"Your matches" drops in 10 dp over `ENTER`, `HEADER_HANDOVER` after the header starts to leave, and after `TRUNK_DELAY`
the trunk grows from "You" over `TRUNK`. As the line reaches each stop, the stop pops from 0.4 on `POP`, its skeleton
fades over `QUICK_EXIT`, its row arrives over `ENTER` (`STANDARD_DECELERATE`; 8 dp from the right, the top card in
place) and its score counts up over `COUNT`. The bottom bar arrives after the third family and the note last, then
TalkBack focus moves to "Your matches". A failed match plays `REJECT` and shows the error state. With animations
removed the results appear at once and "Your map is ready" is still announced. Rows open in place: a tap (`SEGMENT`) grows the row with a
bounds change over `ENTER` (`EMPHASIZED_DECELERATE`) while closing details fade out, the chevron turns over `EFFECT`,
the details rise 8 dp `STAGGER_DETAIL` apart, and the row's stop grows to 1.15 on `EXPAND`. One row is open at a time.
The open row is kept in `SavedStateHandle`, so it is still open after Career family and back, or after the app is
killed in the background; it comes back already open, without animation. A new run closes it.

**Career family.** The hero moves only with the screen transition; its score is set, not counted. The sections rise
16 dp once on arrival (`ENTER`, 50 ms apart, starting `SCREEN / 2` in), never again on the way back. Save keeps one
width. Its fill blends over `EFFECT`, its label and icon cross-fade over `EFFECT`, and the filled bookmark pops in from
0.6 on `POP` (unsaving is a plain cross-fade). It squeezes to 0.96 on `SETTLE` while pressed. A snackbar confirms, with
Undo. In the feedback card the chosen answer fills over `EFFECT` while the other answers fade over `EXIT`. The card
then changes height with a bounds change over `ENTER` while its old content fades out over `EFFECT`. The four reasons
rise 8 dp `STAGGER_DETAIL` apart; the thanks fade in over `EFFECT` instead. "Yes, it
fits" and a reason give `CONFIRM`; "Not really" gives `SEGMENT`. Only the card's title line is a live region.
The status bar has an opaque scrim behind it at every scroll position. While the hero is under the bar the scrim is
the hero's own fill (`pf_primary`), so at the top it doesn't show, and Back and Save slide under a solid bar instead of
under the icons. Over the last 24 dp before the hero's end reaches the bar's bottom edge it blends to `pf_bg`
(scroll-driven, no duration), and the icons turn dark halfway through the blend (light mode only). The scrim is part of
the screen's transition group, so it moves with the shared axis Z transition and changes nothing about it.

**Saved.** The offline banner drops in from the top over `ENTER` (`EMPHASIZED_DECELERATE`) and pushes the content
down on the same duration and curve; going back online it lifts out over `EXIT` (`STANDARD`) with the content
following, and the "Available again when you're online" note fades over `EFFECT`. An interrupted slide carries on from
where it is, and the state found on arrival never animates. "Update my skills" blends its colours over `EFFECT` as it
disables and re-enables. Removing a family (overflow menu or TalkBack action) gives `TOGGLE_OFF` and a snackbar with
Undo (`TOGGLE_ON`); rows appear and go without animation.
A timeline row opens its run in a bottom sheet with the system's sheet slide, none when animations are removed (as the
score sheet). "Show all N runs" / "Show fewer runs" gives `SEGMENT` and adds or removes only the rows past the fifth,
without animation, as on Skills; the line's end moves to the last row shown.

**Profile.** Arriving never animates or announces: the first state is set before the view is attached. Later changes
under the card (the answers, the connection, the study code) move the area with one transition: everything below
slides to its new place with a bounds change over `ENTER` (`EMPHASIZED_DECELERATE`) while what goes fades out over
`QUICK_EXIT` (`EMPHASIZED_ACCELERATE`) and what arrives fades in over `EFFECT` (`STANDARD`). No slot is reserved for
"Update my matches", so the study card below moves by the button's height. When the status row stays and only its
words change, the title and caption cross-fade in place (`crossFadeText`) and the icon fades out over `QUICK_EXIT` and
back in over `EFFECT`. The answer rows use the soft press (`press_scale_soft`); there is no haptic on them.
"+N more" and "Show fewer" (`SEGMENT`) use the same transition, unlike Skills' "Show all", which adds chips without
animation: the chips past the twelfth fade in over `EFFECT` (or out over `QUICK_EXIT`) while the rows below slide over
`ENTER`. With animations removed the chips appear or go at once.
About PathFinder is static: nothing in it moves. The study sync line changes its words in place (`crossFadeText`).

## Navigation
Onboarding stack: Welcome → About you (step 1/3) → Skills (2/3) → Matches, whose first state is matching (3/3).
"Find my matches" opens Matches with `run = true` and clears the stack, so Matches is never on it twice. Cancelling or
backing out of a first run that fails returns to Skills with the picks intact and About underneath.
Bottom navigation (on Matches, Saved and Profile): **Matches · Saved · Profile**. Back from Saved or Profile goes to
Matches. Profile's "Change" buttons open About you or Skills in editing mode: the button reads "Done" and goes back.
A new run on changed answers starts the same way as the first: Profile's "Update my matches" and the Matches banner open
Matches with `run = true`, and Saved's "Update my skills" leads to Skills, whose "Find my matches" does. Each clears the
stack, so back from the refreshed results leaves the app and never lands on an earlier screen.
Every start opens on Welcome. A returning user (a run exists in Room) sees "See my matches", which opens Matches and
clears Welcome, so back from Matches leaves the app.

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
CTA "Build my profile" (a returning user sees "See my matches" instead, and no note); note "Takes about a minute. Your answers are sent securely to work out your matches and aren't
stored." (the profile goes to the model API over HTTPS, is used for the match and is discarded).

### 2. About you (Step 1 of 3)
Header: back button, route-style progress (3 stops), "Step 1 of 3", title "Start with where you are now".
Education radio list in a bordered panel (Secondary school · At university, no degree yet · Diploma or associate degree ·
Bachelor's degree · Master's degree or higher · Something else) – selected row tinted soft with filled check.
Years spent coding: big number + unit, − / + buttons, quick picks 0 · 1 · 2 · 3 · 5 · 10+; help "Include school,
bootcamps and teaching yourself. Starting out? Zero is fine." Years start unset: the number shows a dash, no quick pick
is chosen, "-" is disabled and the first "+" gives 1 (0 is a real answer). Years run from 0 to 50 (the model clips
years of coding there); "-" disables at 0 and "+" at 50, and holding either repeats. TalkBack reads the readout as
one item ("3 years of coding", or "Years of coding not chosen yet"). Footer: hint "Choose your education level and
years of coding to continue" until both are answered; "Continue" disabled until then.

### 3. Skills (Step 2 of 3)
Title "What have you worked with?", body "Pick anything you've actually used, even in a class project."
Search field (searches all categories by name, short label or alias, e.g. "js", "postgres", "k8s"). Segmented tabs
Languages · Databases · Tools · Frameworks with "n picked". Tools holds platforms, build and package tools and game engines;
Frameworks holds web frameworks and libraries (e.g. Pandas, React Native). Options come from the generated
`assets/skill_catalog.json`, most used first. Each tab opens at its 20 most used options plus anything already picked, then
a text button "Show all 55 languages" (databases, tools, frameworks) reveals the rest in place and becomes "Show fewer
languages"; above it a status line "Showing all 55 languages" appears (polite live region, so TalkBack hears the change
while its focus stays on the toggle). A search shows its first 20 matches with "Show all N matches" / "Show fewer
matches" the same way. Expanding only adds chips and collapsing only removes the ones past the cut. Pill chips toggle
and keep one width: a plus when not picked, a check on a primary fill when picked. Each tab reads "Languages, tab 1 of
4, 3 picked" to TalkBack, with "Selected" on the active one.
No results: "No match for “x”" + advice + "Clear search". Footer: horizontal "Your picks" tray of removable chips in
the order they were picked (its height is kept, with "Your picks will appear here" when empty; each chip reads "Remove
Python"), live hint ("Pick at least 3 so there is enough to match on" / "Pick 2 more to continue" / "5 skills picked.
Add more for a sharper match."), "Find my matches" enabled at ≥ 3 skills. Chips, the picks tray and
every other place a skill is shown use the catalog's short label when it has one ("Bash/Shell", "AWS", "SQL Server");
the profile, Room and the API keep the exact survey wording ("Bash/Shell (all shells)").

### 4. Matching (the loading state of Matches, step 3 of 3)
Not a screen of its own: Matches shows it while a run is in progress. The shared step header (route dots with step 3
current, "Step 3 of 3", "Mapping your routes", "This usually takes a few seconds."); its back button is labelled "Cancel
matching" and cancels, as system back does. Card with progress bar and three steps (Reading your profile / Comparing
with developers, "Skill sets from the Stack Overflow 2023–2025 surveys" / Ranking career families): done = green
check that pops, current = ringed dot, waiting = grey outline; TalkBack reads each step with its state, for example
"Reading your profile, done", "Comparing with developers, in progress" or "Ranking career families, waiting".
Steps advance on real events (request built, model answered, run saved); a step faster than
400 ms stays on screen that long. Footnote "Compared against 120,450 developer profiles" (the training set; the number
comes from the catalog's `train_rows`). Below the header the route list shows as a skeleton with the real rows' shape
(stops in `pf_soft`, grey bars pulsing every 1.2 s). The bottom navigation stays away.
Cancel: with earlier results, they show again with the snackbar "Update cancelled. These are your earlier matches.";
on a first run, back to Skills. Once the run is saving it can no longer be cancelled: the header says "Almost done.
Saving your matches." and the results follow. Done: the header says "Your map is ready" (announced) and hands over to
the results (see Motion).
Before a run fails, the app tries once more after 2 s if the model call dropped (a failed lookup, a refused or timed-out
connection, a 5xx), with the step unchanged; a 4xx fails at once. The worst case is a server that accepts the call
and never answers: 30 s read timeout, 2 s, 30 s again, so about 62 s before the error, with Cancel working throughout. Screens that lead to a match (Welcome, About, Skills,
Profile) wake the API in the background (`GET /health`, at most every 3 minutes, never offline, nothing about the
student), so the match reuses an open connection.
Error state: broken-route icon and copy that blames the connection only when the phone has none. Offline:
"PathFinder couldn’t connect", "New matches need an internet connection. Your profile is saved, so you won’t need to
fill it in again. Results from earlier runs still open offline." Online (the server could not be reached): "PathFinder
couldn’t reach its server", "This is usually brief, so try again in a moment. Your profile is saved, so you won’t need
to fill it in again." The copy is chosen as the run fails and stays until the next try. Buttons "Try again" and, only
when an earlier run exists, "Open earlier results". Back (button or system) goes to the earlier results, or to Skills on a first run.

### 5. Matches
"Your matches" + "Based on N skills, <education> and Y years of coding." While offline, a caption under it says when
the stored results were made: "Results from 13 Oct 2026" (Saved writes run dates the same way).
After the answers changed, the header adds a soft banner: "Your answers changed since these matches."
with a secondary "Update my matches" (a new run, as from Profile). The button follows Profile's rules: when a run can't
start it is disabled with the reason under it, "Pick at least 3 skills to update your matches" after skills were removed
while editing, or "Available again when you're online". Showing or hiding the banner or that reason redraws the header
only, so an open row stays open.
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
you reconnect."). **Saved families** (a heading, marked as one): each row has an icon tile, the name and an overflow
with "Remove from Saved", also offered as a TalkBack action; Undo in a snackbar above the bottom navigation puts the
family back with its original score and date. A family in the latest run shows its score there, "70% on your latest
run", and under it, in small muted text, the change since saving: "Up 6 points since you saved it", "Down 4 points since
you saved it" or "Same as when you saved it" (plurals for 1 point). TalkBack reads the row as one item: "Data & AI, 70
percent on your latest run, up 6 points since you saved it". A family missing from the latest run keeps "64% when you
saved it". When there are runs but nothing is saved, a soft box under the heading says "Save a family from its page to
keep it here."
"How your matches moved" timeline: date, skill count, top family, %, change sentence ("Data & AI moved to the top, ahead
of Web development.", "Still your closest match, 44% last time." or "Your first run."). When the top family's score
moved since the run before, a caption line in accent colour adds "Up 12 points" or "Down 3 points" with an up or down
arrow that TalkBack skips (the words carry it). When the top family changed, it is compared with that family's own
score in the older run; no change, a first run or an older run that can't be read shows no line. Past five runs the list
shows the newest five, then a text button "Show all N runs"; expanded, it reads "Show fewer runs" and a polite status
line above it says "Showing all N runs". The choice survives rotation.
Each timeline row is a card with a chevron; a tap opens that run in a bottom sheet (TalkBack action "Open run"). The
sheet works offline from the stored run: the date as its title (a heading, also the pane title), "Based on N skills,
<education> and Y years of coding.", and "Scored by an earlier version of PathFinder" when the run records a model
other than the one this build ships. Then **Your matches on this run**: all six families as soft-filled records on a
small route, highest first, the first marked "Closest match", each read as "Closest match, Data & AI, 44 percent" or
"Web development, 31 percent". Then **Skills on this run** as static chips, read as one line, and a Close button. It
opens fully, scrolls at large text, hides its handle from TalkBack and has no slide with animations removed. A run
whose stored data can't be read says "This run can’t be shown" instead.
"Update my skills" (disabled offline with "Available again when you're online"). Empty state: "No routes saved yet" +
"Build my profile".
The last control always clears the bottom bar, at 200% text and 360dp wide too, and the run sheet scrolls to Close
clear of the gesture bar. The empty state can only be reached without a finished run, which the bottom bar does not
allow today; it stays as a fallback.

### 8. Profile
"Your profile" + "PathFinder matches you on these answers." One content card (soft shadow) with three sections split
by soft dividers: Education (label + the answer), Years of coding, and Skills as green check chips in pick order (up to
12, then a "+N more" chip; TalkBack reads the chips as one line). Each answer row, and the Skills header, is one tap
target (at least 56dp, row ripple, soft press) that opens About you or Skills in editing mode. "Change" stays at its end
as the visible affordance and follows the row's pressed state; it is not a separate button or TalkBack stop. TalkBack
reads one stop per row: "Education, At university, no degree yet, Change", "Years of coding, 3 years, Change",
"Skills, Change". The answers shown are the draft, so a change shows here at once and works offline.
The "+N more" chip is the last chip, soft-filled in accent text (not a green pick), at least 48dp to touch. A tap
opens every pick in place, in pick order: only the chips past the twelfth are added, and the chip becomes "Show fewer",
which removes just those again. TalkBack reads the chip as "Show all 15 skills" or "Show fewer skills", focus stays on
it (with explore by touch on, it is scrolled back into view), and a polite status line under the chips says "Showing
all 15 skills" while the list is open. The open state survives rotation. The chip group reads as one line ("Python,
SQL, ... and 3 more skills"). Under the chips, a small muted line counts the picks by Skills tab: "4 languages,
2 databases, 4 tools and 3 frameworks" (plurals; a tab with nothing picked is left out). It shows whenever a skill is
picked.

Under the card, a **status row** says what the matches on screen are based on (one TalkBack stop; only its title is a
live region). The icon sits beside the title's first line at any text size and is decorative; the words carry the state.
- Matches use the answers: check icon (`pf_green_icon`), "Your matches use these answers", caption "Matched on 19 Oct
  2026" (the run's date as Saved writes it). No button: nothing to do.
- Answers changed: route icon (`pf_accent`), "Your answers changed since your matches on 19 Oct 2026", and "Update my
  matches" (primary) under it.
- A study code entered after the run on screen: route icon, "Your matches were made before you joined the study", and
  "Update my matches". Changed answers win when both apply.
"Update my matches" opens Matches with a new run when the phone is online. While something still has to be fixed it
stays, disabled, with one reason line under it, most fixable first: "Add your education and years of coding to update
your matches", "Pick at least 3 skills to update your matches", "Available again when you're online". Before the first
run there is no status row, only the button with its reason. After a student joins the study, Update stays available
until a run carries their code (runs record the code they were made under), so someone who already has matches can make
a coded run without changing an answer. Right after a restart, the row waits until the run list has loaded, because
without the run's date it has nothing true to say. When the title and the reason change together, only the title is
announced. How the area moves: Motion, "Profile".
Last on Profile, a plain section (no panel; it is content) headed **About PathFinder**: "App version 0.5.0", "Model
version 2026-10-13-hgb-sqrt-2023-25-allq" (the latest run's model; hidden before the first run or when the run recorded
none), "Compared with 120,450 developer profiles", the survey credit ("Skill data: Stack Overflow Developer Survey 2023
to 2025, under the Open Database License (ODbL).") and the O\*NET credit as on Career family. Each line is one TalkBack
stop. A text button "How to read your scores" opens the score sheet for the latest run; it is hidden before the first
run.

**Study card** (Phase 2; only in builds made with a study key, so most installs never show it). Last on Profile:
`bg_card_outline` panel, 20dp padding, one full-width `Widget.PF.Button.Secondary`.
- Not joined: `PF.Title` heading "Taking part in the PathFinder study?" + "Enter study code".
- Joined: "Study code P07. Your answers are shared with the PathFinder team." (body size, ink, polite live region so
  TalkBack reads it once on joining) + "Stop sharing". Stopping takes effect at once with no confirmation: nothing more is
  sent, and the student can join again with the same code.
- Only runs and answers created after joining carry the code and are synced; earlier ones stay on the phone. So a
  participant joins first, then updates their matches.
- While joined, a small line under the code says what is still on the phone: "Everything is sent to the PathFinder
  team", or what is waiting, for example "2 matches and 1 answer waiting to send" (a withdrawn answer counts as an
  answer). It is not a live region, so background syncs never interrupt TalkBack.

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

Added with the motion work (13 Oct):
- One announcement per change. While a value runs (the years roll, count or hold), the readout's live region is off
  and its description waits; when it settles it reads the final value once. Percent count-ups give TalkBack the final
  value from the start. On Career family only the feedback card's title line is a live region.
- Matches announces "Your map is ready" when results arrive (with or without animation) and then puts TalkBack on
  "Your matches"; the loading steps read "done", "in progress" or "waiting".
- Welcome skips its intro when TalkBack's explore by touch is on, and reads the map as one item ("Six routes leading
  from you, one to each tech career family: ..."); the family labels and the "You" caption are hidden from it.
- Matches rows say "Expanded" or "Collapsed", and their action reads "Show details" or "Collapse".
- Skills tabs say their position and count ("Languages, tab 1 of 4, 3 picked") and "Selected"; tray chips say
  "Remove Python".
- A hidden bottom bar is hidden from TalkBack and focus.
- 48dp floor for every control, including the segment tabs and the years buttons. From 130% text the Skills header
  scrolls away (search and tabs stay pinned); from 150% the Skills intro line and the long search hint are dropped and
  Welcome's steps stack.
- Disabled text (`pf_disabled_ink`) meets 4.5:1 on the disabled fill in both themes.
- With "remove animations" on, every screen shows its final state at once and keeps its haptics and announcements.

## Earlier drafts (history)
- Draft 1: teal #0F766E, Sora + Public Sans, cards with score rings (canvas top row).
- Draft 2: taste-skill pass – Geist/Geist Mono, monochrome + emerald #047857, hairline lists (canvas middle row).
- Figma v1/v2: violet → teal, Lexend Deca; v2 tokens + components only.
- Draft 3 (this): route map, #0369A1 on #F0F9FF, Space Grotesk + DM Sans. Figma snapshot (pre-polish):
  https://www.figma.com/design/vAmBfvsOAlK976rxNQWSvQ

## Draft 4 "living map" (play version)
The play version is being built to this draft; everything above stays the spec for the study version. Artboards for every screen and state, light and
dark, are in `docs/design-reference/draft4/` (open `index.html`). `docs/design-reference/draft4/README.md` holds the
tokens with their hex values, the six family lines (a colour, a stop shape and an icon each), type, components, the
motion storyboard with the proposed `Motion.kt` additions, the accessibility notes, the measured contrast (text
4.66:1 or better, lines and outlines 3.63:1 or better) and colour-blind figures (closest family pair 12.0 under
simulated colour blindness), the one-score rule (each score shown once, as its number with the calibrated word), the
200% text artboards, the review scores (Nielsen 35/40, native audit 18/20, against 27/40 and 12/20 on 13 Oct),
and the design choices left open.

**In code, play flavour only (22 Dec).** The play
build turns on `R.bool.pf_draft4` (`src/play/res/values/bools.xml`); the study build keeps every Draft 3 value and
draws exactly as before. Family lines, trunk and casing live in `res/values/lines.xml` (read by shared code); tokens
only play screens use (gradient fill, raised, outline, track, and Draft 4's lighter `pf_grid`) live in
`src/play/res`. `ui/FamilyLine.kt` pairs each family with its colour, stop shape and icon (Mobile uses the README's
capsule; the rounded square read too close to DevOps's square at small sizes; change it there). Every route line and stop is drawn by `ui/RoutePainter.kt`:
Welcome's six routes take their family colours, cased, with shaped stops and the glowing "You"; Matches has a neutral
trunk with a cased branch per family to a shaped stop, the closest filled and glowing; the closest-match card takes the
two-stop fill. `LineContrastTest` fails the build if a line drops under 3:1 on bg, surface, soft or raised.

**Figures (play).** Where the study version quotes 120,450 developer profiles and the 2023 to 2025 surveys, the play
version quotes its own models' training data: 134,013 profiles and 2023 to 2026.

**Wording for everyone (play).** Anyone can install play, so where the study copy says "the Careers Office", play says
"a careers adviser" (the Matches note, the score sheet and the summary card), and the O*NET credit says "adapted for
PathFinder". `PlayFlavourTest` fails if a shared line brings either wording back.

**Privacy and your data (play, `R.bool.pf_privacy`; off in study).** Opens from a card with one row, "Privacy and your
data", on Profile above About PathFinder. Off in study because a participant's answers are also on the study server.
- **What it says.** That matching runs on the phone, with no account and no internet permission; what is kept, as three
  rows (answers, matches and saved families, plans and feedback); and what Android backup does: a copy in the user's own
  Google account, which the developer cannot see. The backup card replaces the artboard's "Never collected" list.
- **Delete everything** is the secondary button in the danger colour (`Widget.PF.Button.Danger`, `pf_danger`), with a
  bin icon and a caption, so colour is never the only sign. It asks first: the dialog names what goes and says it
  can't be undone, short enough that "Keep my data", the way out, is in view at 200% text. The backup card says that
  the last backup stays until the next one replaces it.
- **What it does** (`AppViewModel.deleteEverything`, `AppDatabase.eraseEverything`). Stops a match in progress, empties
  every table and the row counters, rebuilds the file so no deleted text stays in it, clears the preferences and the
  answers kept for a restart, and opens Welcome with an empty back stack as on a first start. Welcome says "Everything
  is deleted from this phone." If the phone cannot do it, nothing changes on screen and a snackbar says to free space.
- **Motion and touch.** Shared axis X, as Profile's other rows; the CONFIRM haptic when it is done, REJECT if it fails.
  Each kind of data is one TalkBack stop, and the card titles are headings.

**Compare two families (play, `R.bool.pf_compare`; off in study).** Opens from "Compare" beside "Open details" in an
open Matches row (under it from 150% text) and from a saved family's menu, where it is also a TalkBack action. A saved
family offers it only when the latest run has another family. A sheet, "Compare Data & AI with", lists the run's other
families in rank order, each with its icon, name and score; "Change the second family" opens the same sheet with a
check on the current one.
- **What counts where** (`ui/CompareState.kt`). The model on the phone works out what each skill adds to each family
  for the run on screen, wants included. In whole points, a skill that adds to both is shared, one that adds to a
  single family belongs to that branch, and one that adds to neither is left out. Each branch then takes its three best
  gains. A gain can appear on both branches, with each family's own points.
- **Drawing** (`ui/CompareRouteView.kt`, through `RoutePainter`). Two 5dp lines leave "You" 8dp apart; a skill that
  helps both is an ink-ringed stop across them, "Python helps both". Then the lines part. Filled stops are skills the
  student has, hollow ones are gains ("Pandas +11"), and both ends are larger filled stops with the family's name and
  its score, shown once. From 150% text, or when a skill's longest word does not fit its column, the branches run one
  under the other with labels at full width. The caption says what the numbers are.
- **In words**, a soft box with three groups: "Shared", "Only Data & AI" and "Only Web development", each with the
  skills held and "Would add most: ...". An empty group says so. TalkBack reads the drawing as one item (both families
  and scores) and each group as one, with gains as "Pandas, about 11 points".
- **Scores** are the run's own as stored. A run from an earlier model adds "These scores come from an earlier version of
  PathFinder. The skills and gains use today's model." A saved family missing from the latest run shows "4% when you
  saved it" in place of a score. If the model cannot work out one of the families, a note says so and nothing is drawn.
- **Motion.** The screen opens with shared axis Z. Both lines draw over `ROUTE_DRAW`, the second `ROUTE_STAGGER` later,
  each stop showing as its line gets there; the labels are there from the start. It draws once per pair, not on the way
  back or after a rebuild, and is simply there when animations are removed. No haptic.

**Journey (play; study keeps Saved, section 7).** The Saved tab grown up, labelled Journey with a chart icon. It is the
one screen in Compose (`src/play/java/.../ui/journey`), hosted by play's own `SavedFragment`; study's `SavedFragment`
and its layouts are in `src/study`. `JourneyTheme` reads the `pf_` colours and the PF text styles from the XML resources,
so there is one source for both, and the chart draws through `RoutePainter`. From top to bottom:
- **The chart**, "How your matches moved": the last twelve runs that can be read, evenly spaced, oldest first, one cased
  line per family in its colour. Each line ends in its family's stop, the closest filled and glowing. The scale starts
  at 0 and ends at the next 20 above the best score.
- **The sentence** (`journeySummary`, tested) says what the latest closest match did: "Across 7 runs, Data & AI rose from
  30% to 44%." It has its own words for a fall, no change, a tie, one run, and runs that can't be read.
- **Models are kept apart.** A line breaks where the model that scored the runs changes, and a note says why. The
  sentence, "Up 3 points" on a run and "Up 6 points since you saved it" compare scores from one model only; across two
  models the row says so instead. Play has two models (with and without the Interests answers), so this happens without
  an app update too. A run that does not record its model is compared with nothing.
- **The legend** names each line with its stop, short name and score on the run shown, two columns, one from 150% text.
  The artboard's names at the line ends would sit on top of each other, as four families are often within a few points.
- **Picking a run.** The whole chart is one touch target: a tap takes the nearest run, marks it with a dashed line, moves
  the stops and the legend's scores to it, and brings its row up the list with a heavier outline and a ringed stop.
- **Saved families** and **Runs** keep what Saved does: the change since saving, Compare and "Remove from saved families"
  in the row's menu and TalkBack's actions, Undo, the run sheet, "Show all N runs". There is no offline state, as
  play never needs a connection.
- **TalkBack** reads the chart as one adjustable control: "Run 3 of 7, 15 Oct 2026. Data & AI, 35 percent, ..."; swiping
  up or down changes the run and a double tap goes to its row, which is marked selected.
- **Motion.** The lines draw over `TRUNK` once, on first arrival. "Replay" steps through the runs at 400 ms each with
  `SEGMENT` at each run, and becomes "Stop". With animations removed the chart is whole at once and there is no Replay.
- **Empty:** "No routes saved yet", "Your journey starts with your first match. Each later run adds a point to the
  chart." and "Build my profile".
- **Storage.** It reads the `runs` and `saved_families` tables and keeps nothing of its own, so "Delete everything"
  already clears it.
