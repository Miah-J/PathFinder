# PathFinder motion and micro-interaction benchmark

Research date: 13 Oct 2026. Scope: native Android (Kotlin, XML Views, Material Components, minSdk 24, targetSdk 35).
Everything below is summarised in my own words. Evidence tags used throughout:

- **[Spec]** official design guidance (m3.material.io, developer.android.com design pages, Apple HIG / WWDC)
- **[Source]** read directly from library source, AAR resources or release notes (exact values)
- **[Research]** peer-reviewed or published user studies
- **[Observed]** behaviour visible in the shipping app; no published numbers, values are my estimate
- **[3rd-party]** reconstruction by an outside writer; treat numbers as indicative only

Reference images saved in `research/motion/` (list at the end).

---

## 0. Headline findings (read this first)

1. **PathFinder's screen transitions cannot do predictive back today.** The nav graph uses `res/anim` (`Animation`)
   files; Fragments only seek `Animator` and AndroidX `Transition` during the back gesture, and the manifest has no
   `android:enableOnBackInvokedCallback`. The fix needs **no new dependency**: MDC 1.12.0 (already in the app) made
   `MaterialSharedAxis`, `MaterialFadeThrough`, `MaterialFade` and `MaterialElevationScale` seekable, and the app already
   pulls Fragment 1.8.5 plus (transitively) at least Activity 1.8.1 and Transition 1.5.0, the minimums required. Android 16 forces predictive back on once targetSdk is 36. [Source][Spec]
2. **Material 3 Expressive is stable for Views since MDC 1.14.0 (13 May 2026).** Latest on Google Maven as of today is
   still 1.14.0. Spring theme attributes and `LoadingIndicator` arrived earlier, in 1.13.0 (3 Sep 2025). The bump from
   1.12.0 is compatible with PathFinder's toolchain (compileSdk 35, AGP 8.7.3, minSdk 24). [Source]
3. **Exact M3 spring tokens** (stiffness / damping ratio): Expressive spatial fast 800/0.6, default 380/0.8, slow 200/0.8;
   Standard spatial 1400/0.9, 700/0.9, 300/0.9; effects (both schemes) 3800/1, 1600/1, 800/1. Spatial springs may
   overshoot; effects springs (colour, opacity) never do. [Source: MDC `motion/res/values/tokens.xml`]
4. **The Matching screen pads real work with fixed delays** (600 ms before and 500 ms after the model call in
   `AppViewModel.runMatching`). The research on waiting supports showing the work (labour illusion), but not inventing
   it. Replace padding with a minimum dwell per real phase. [Research]
5. **Haptics can become semantic for free.** `androidx.core` 1.13.1 (already a dependency) ships
   `HapticFeedbackConstantsCompat` + `ViewCompat.performHapticFeedback`, which map `TOGGLE_ON`, `SEGMENT_TICK`,
   `CONFIRM`, `REJECT` etc. to safe fallbacks on API 24-33. [Source]
6. **SpringAnimation does not honour "Remove animations" below API 33.** `androidx.dynamicanimation` only reads the
   animator duration scale on API 33+, so every spring must stay behind `motionEnabled()`. [Source]
7. **18-24 year-olds** (PathFinder's main users) showed up to 87% preference for expressive designs in Google's
   46-study, 18,000-participant M3 Expressive research, and key elements were spotted up to 4x faster. [Research, Google]

---

## 1. Motion token table PathFinder could adopt

Convention: keep tokens in one Kotlin file (`ui/Motion.kt`) plus theme attributes, so XML and code share values.
Spring settle times are my simulation (mass 1, settle = within 1% of target).

| Token | PathFinder use | Duration or spring | Easing (cubic-bezier) | Android implementation | Source |
|---|---|---|---|---|---|
| `press.in` | Finger down on buttons, chips, stops, quick picks; cards/rows use the soft variant | 100 ms; scale 0.97 (controls), 0.985 (cards, rows) | standard (0.2, 0, 0, 1) | Existing `animator/press_scale*.xml` StateListAnimator; set `android:duration="?attr/motionDurationShort2"` and `android:interpolator="?attr/motionEasingStandardInterpolator"` | Emil Kowalski 7 tips; MDC Motion.md |
| `press.out` | Release | 160-180 ms back to 1.0 | standard (0.2, 0, 0, 1) | Same selector, default item (current 180 ms is right) | Emil (release always snappy) |
| `select.pop` (expressive fast spatial) | Chip on/off, save toggle, stop pop, check icon | Spring k=800, damping 0.6 (about 220 ms, 9% overshoot). Start scale 0.92, never 0 | none (spring) | `SpringAnimation(v, DynamicAnimation.SCALE_X)` with `SpringForce(1f).setStiffness(800f).setDampingRatio(0.6f)`; keep one instance per view and call `animateToFinalPosition()` so fast repeat taps retarget instead of restarting | MDC `m3_sys_motion_expressive_spring_fast_spatial_*` |
| `spatial.fast` (standard) | Segmented-tab indicator slide, picks-tray neighbours shifting | k=1400, damping 0.9 (about 140 ms, 0.1% overshoot) | none | `MotionUtils.resolveThemeSpringForce(ctx, com.google.android.material.R.attr.motionSpringFastSpatial)` (MDC 1.13+), or the constants directly | MDC Motion.md |
| `spatial.default` (expressive) | Expand/collapse a match row, feedback panel, offline banner | k=380, damping 0.8 (about 320 ms, 1.4% overshoot). For layout (height) changes use the curve twin: 300 ms emphasized | emphasized path `M0,0 C0.05,0 0.133,0.06 0.167,0.4 C0.208,0.82 0.25,1 1,1` | Translation: SpringAnimation. Height: `TransitionManager.beginDelayedTransition(parent, ChangeBounds().setDuration(300).setInterpolator(emph))` where `emph = MotionUtils.resolveThemeInterpolator(ctx, R.attr.motionEasingEmphasizedInterpolator, ...)` | MDC tokens; M3 easing pairs |
| `effects.fast` | Chip fill colour, radio fill, label colour, icon cross-fade | k=3800, damping 1 (about 110 ms); curve twin 100-150 ms | standard (0.2, 0, 0, 1); no overshoot ever | `ValueAnimator.ofArgb(from, to).setDuration(150)` or SpringAnimation on `ALPHA` | MDC tokens; M3 "effects never overshoot" |
| `enter.element` | Rows, cards, hints, CTA rising in | 250-400 ms (smaller element, shorter); rise 8-16 dp; stagger 30-80 ms | emphasized decelerate (0.05, 0.7, 0.1, 1), or PathFinder's `EaseOut` (0.23, 1, 0.32, 1) | Existing `rise()` in `Ui.kt`; XML: `?attr/motionEasingEmphasizedDecelerateInterpolator` | M3 "emphasized decelerate 400 ms enter"; Emil stagger |
| `exit.element` | Collapsing content, removed chip, skeleton out, hint out | 150-200 ms (always shorter than the matching enter) | emphasized accelerate (0.3, 0, 0.8, 0.15) | `?attr/motionEasingEmphasizedAccelerateInterpolator`, `?attr/motionDurationShort4` (200) | M3 "exit 200 ms" |
| `screen.axis` | Forward/back: Welcome, About, Skills, Matching, Family, Profile | 450 ms; 30 dp slide plus fade-through. The emphasized curve is front-loaded (about 77% of the distance by 112 ms, 91% by 180 ms, 95% by 225 ms), so it reads faster than its length | emphasized path | `MaterialSharedAxis(MaterialSharedAxis.X, forward)` as enter/exit/reenter/return transition in each fragment's `onCreate`; remove `enterAnim`/`exitAnim`/`popEnterAnim`/`popExitAnim` from nav actions. Seekable for predictive back | MDC source (`motionDurationLong1` = 450 in M3 themes) |
| `screen.tab` | Bottom nav: Matches, Saved, Profile | 450 ms; incoming scales from 0.92 | emphasized | `MaterialFadeThrough()` (seekable) | MDC source |
| `screen.container` | Closest-match card into Career family hero | 500 ms enter, 400 ms return; content cross-fade over the first 25% | emphasized | `MaterialContainerTransform()` as `sharedElementEnterTransition`, `FragmentNavigatorExtras(card to "family_hero")`. Not seekable (no predictive preview) | MDC source |
| `hero.draw` | Welcome routes drawing from "You" (once per install) | each route 600-900 ms, 120 ms stagger; CTA visible by about 900 ms | emphasized decelerate | Existing AVD `trimPathEnd`; tap anywhere jumps to the end state | DESIGN_SPEC; M3 "duration grows with area" |
| `hero.trunk` | Matches trunk growth (once per run) | 800 ms (`motionDurationExtraLong2`) instead of 1100 ms | existing EaseInOut (0.65, 0, 0.35, 1) | Existing ValueAnimator; fire each stop's `select.pop` when the trunk tip crosses that stop's centre | M3 duration scale; Apple "motion grows from the source" |
| `number.count` | Match % on closest-match card and Family hero; years value | count-up 600 ms; single-step roll 200-240 ms | standard decelerate (0, 0, 0, 1) or `EaseOut` | `ValueAnimator.ofInt(0, pct)` writing the TextView; `fontFeatureSettings = "tnum"` so digits do not jitter | Robinhood Ticker default 350 ms; M3 |
| `loading.shimmer` | Matching skeleton preview | 1,000-1,500 ms per sweep, left to right, about 20 degree tilt; replace the alpha pulse | linear | `LinearGradient` shader translated by a repeating ValueAnimator on a custom drawable | Facebook Shimmer defaults (1000 ms, 20 deg); Chung 2018 study |
| `loading.indicator` | Any wait of 200 ms - 5 s with unknown progress (remote model call) | Built-in morph loop through 7 M3 shapes; 48 dp default (24-240 dp) | built-in | `com.google.android.material.loadingindicator.LoadingIndicator`, style `Widget.Material3.LoadingIndicator` (MDC 1.13+, works under the normal Material3 theme; shows a static shape when animations are off) | M3 loading indicator guidelines |
| `back.preview` | System and in-app predictive back | Progress-driven, no fixed duration: outgoing screen to 90% scale, 8 dp edge gap, fade-through crossover at 35% progress | standard decelerate (0, 0, 0, 1) applied to gesture progress | Handled by Material transitions + Fragment 1.7+; nothing custom needed | Android predictive back design page |
| `haptic.sync` | Every haptic | Fire at the visual moment the user caused (press-down for toggles, completion for CONFIRM) | n/a | `ViewCompat.performHapticFeedback(v, HapticFeedbackConstantsCompat.X)` | Android haptics principles |

Rules that sit on top of the tokens (all sourced in Appendix A):

- Spatial properties (position, scale, size, corner) may bounce a little; colour and opacity never.
- Exits are shorter than entrances; nothing enters from scale 0 (start at 0.9-0.95 with opacity).
- One authored, orchestrated reveal per screen at most; everything else is feedback.
- Things touched tens of times per session (chips, tabs, rows) get tiny, interruptible motion with no stagger.
- Stagger never blocks input; any intro can be skipped by touch.
- Reduced motion = final state instantly; text and live-region announcements still change.

Reduced-motion helper (fixes the API < 33 spring gap):

```kotlin
fun Context.motionEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
    else Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
// Always check before starting a SpringAnimation: dynamicanimation only reads the duration scale on API 33+.
```

---

## 2. Benchmarks: what the best apps do, and where it lands in PathFinder

### 2.1 Material 3 Expressive (Google, May 2025 onward)
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Two-speed spring system: spatial springs overshoot slightly, effects springs are critically damped [Source] | Movement feels physical, colour never "wobbles"; one token set makes the whole app feel consistent | Every screen (token table) |
| Button group press: the pressed button widens about 15% and neighbours give way (`app:childSizeChange` 15% when pressed) [Source] | Touch becomes visible as a shape change, not only a ripple; groups feel connected | Skills segmented tabs; Family "Yes, it fits / Not really" pair |
| Button shape morphs on press and on selection (corner radius changes; round and square variants) [Source] | State is shown by shape as well as colour, which also helps colour-blind users | Primary CTAs; feedback buttons |
| Loading indicator: a 7-shape morph loop for waits of 200 ms - 5 s; no indicator under 200 ms; real progress over 5 s [Spec] | The thresholds stop flicker on fast loads and avoid fake progress on unknown waits | Matching, when the remote model call is slow |
| Wavy progress indicator (linear: 3 dp amplitude, 40 dp wavelength; indeterminate 20 dp) for longer or more expressive waits [Source] | A gentle travelling wave makes a static bar feel alive without speeding up | Optional on the Matching progress bar |

### 2.2 Android platform motion and haptics
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Predictive back: as you swipe, the current screen shrinks to 90% with an 8 dp gap and the previous screen fades through at 35% progress; release commits, drag back cancels [Spec] | Users can peek before committing; nothing is lost by an accidental back | About, Skills, Matching, Family, Profile |
| Shared axis X for forward/back (30 dp slide plus fade) [Source] | Spatial model: forward goes right, back comes from the left, symmetric paths (also Apple's rule) | Onboarding stack |
| Fade through for top-level tabs, incoming at 0.92 scale [Source] | Signals "different place, not deeper", no false spatial relation | Bottom nav Matches / Saved / Profile |
| Container transform: a card grows into the full screen that it opens [Source] | Unbroken object identity; the user never loses what they tapped | Closest-match card into Career family |
| Haptic vocabulary: CONFIRM, REJECT, TOGGLE_ON/OFF, SEGMENT_TICK, SEGMENT_FREQUENT_TICK; "if the choice is buzzy haptics or none, choose none" [Spec] | Distinct, crisp clicks that match the meaning of the action; system-consistent | Section 3 map |

### 2.3 Transit and map apps (the closest analogue to the route-map motif)
**Citymapper**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Live journey status: countdowns, live arrival times and stop counts update in place, then a clear "Get off now" prompt [Observed, Pratt IxD critique 2026] | Continuous system status; you always know where you are on the line | Matching: step stops tick off as real phases finish |
| Real-world line colours reused (e.g. NYC subway colours) [Observed] | Recognition over recall; colour is identity, not decoration | Matches: one accent colour = "your route"; weaker stops in `pf_mid` |
| Criticised: the walking leg stayed highlighted after boarding, and no explicit "trip complete" signal [Observed, Pratt IxD critique Sep 2026] | Shows the cost of progress UI that lags reality or ends silently | Matching must flip steps exactly when work finishes and end with a clear completion beat |

**Transit (transitapp.com)**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| GO mode counts stations down one by one, even underground, fully offline [Official blog, Oct 2024] | Small, frequent, honest progress steps; offline trust | Matching narration; Saved works offline |
| Toggling lines: remaining lines re-centre and shared stops change colour to the line they now belong to [Official blog] | The map re-flows instead of jumping; stop colour carries meaning | Saved timeline: when the top family changes, the stop moves and recolours |
| Single-line stops are circles in the line colour; multi-line stops are white bars across lines [Official blog] | Stop shape encodes "shared vs single" without text | Matches: closest-match stop is the haloed large stop; skills shared by several families could use a bar marker |
| 6.0 ETA cards: the key number is large (font up from 18 to 60 pt), extras grouped beneath [Official blog, Aug 2025] | Hierarchy: the one number you came for is unmissable | Closest-match % big, reasons and roles grouped under it |

**Google Maps transit** [Observed unless noted]
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Collapsed "N stops" segment expands in place to list every stop | Detail on demand without leaving the route | Matches rows expand in place (already in spec) |
| Walking legs dotted grey, ride legs solid in line colour | Line style encodes kind of travel | "Worth adding" skills on dashed connectors (already `pf_mid` dashed) |
| Real-time status shown by colour and icon: green on time, red delayed, black not live [Google help] | Status never by colour alone | Saved offline state: icon + text, not colour only |

**Moovit / Apple Maps** [Official help pages / Observed]
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Moovit Live Directions: stops remaining and "get off" alerts, keeps working with the phone locked | Progress continues in the background; you are told when it matters | Matching: if the user leaves, results are waiting in Saved |
| Apple Maps: tap a station to see upcoming departures in place | Spatial anchor first, detail second | Family "Common roles" as stops; tap a role stop to show its line in place |

### 2.4 Delight benchmarks
**Duolingo**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Lesson progress bar always moves forward, even after a wrong answer (fill about 300 ms ease-out) [3rd-party] | Never punishes; momentum is visible | Skills "Pick 2 more" counter and Find-my-matches enabling |
| Lesson complete: mascot settles, a results card slides up then widens to reveal stats, then the CTA [Observed, 60fps.design] | Staged reveal: celebration, then facts, then next action | Matching done: title swap, then "See my matches" |
| Streak milestones as a "power-up" transformation, timed through several rough animation passes [Official blog] | Rare events earn a bigger moment; timing tuned by iteration | Matches reveal is the one big moment; nothing else competes |
| Primary buttons with a thick bottom edge that collapses on press (about 4 px) [3rd-party] | Physical depth on press | Optional: PathFinder's 0.97 press is the quieter equivalent |

**Headspace**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Breathing guide paced to breath (reported 4 s in, 2 s hold, 6 s out, ease-in-out) [3rd-party] | Slow loops calm instead of hurry | Matching skeleton: slow steady sweep (1-1.5 s), never a fast flicker |
| Rounded, soft shapes and gentle colour shifts during waits [Observed] | Waiting feels cared for, not stalled | Matching card |

**Spotify Wrapped**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| One statistic per card, built up then revealed, tap to advance [Observed] | Anticipation without hiding information for long | Closest-match card appears first, then the other five |
| Motion is data-driven: designers author in Rive/Lottie, code feeds real numbers (2025: Rive) [Official engineering + Rive blog] | Animation reflects the user's own data, not a canned loop | Trunk length, stop sizes and % all come from the result |
| Built-in share cards [Observed] | The payoff leaves the app | Family "Share summary" (plain text today) |

**Revolut / Monzo** [Observed; community feedback]
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Balances and amounts roll digit by digit when they change | Change is legible: you see from-to | Match % count-up; years value roll |
| Tapping a pot or account animates into detail and reverses on the way back | Symmetric paths keep the spatial model | Container transform card to Family |
| Monzo users complained the swipe haptic fires when the card lands, not when they act | Haptic timing matters as much as the haptic | `haptic.sync` rule |

**Airbnb**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Photos enlarge on tap into the listing (parent-to-child shared element) [Google Design case study] | The thing you tapped becomes the next screen | Closest-match card into Family hero |
| 2025 redesign: animated 3D icons in the category switcher [Press] | Selection gets a tiny reward; still one tap | Bottom nav selected icon could play a 150 ms nudge (optional, low priority) |

**Arc Search, Linear mobile, Things 3 (restraint)**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Arc "Browse for Me" reads several pages and then shows the sources it used at the top of the built page [Press review] | The wait is explained by showing the work and its sources | Matching footnote "Compared against 24,127 developer profiles"; Matches note naming the survey |
| Linear mobile is fully native (Swift/Kotlin) for speed [Official] | Frequent actions feel instant; motion never slows work | Keep chips, tabs and steppers fast and unstaggered |
| Things 3: a task pops into a card in place while the rest of the list fades back; haptics on pick-up and on the Magic Plus drag [MacStories review] | Focus without navigation; physical feedback on grabs | Matches row expansion (optionally dim siblings to 70%) |

**Apple Fitness rings**
| Micro-interaction | Why it feels good | PathFinder screen |
|---|---|---|
| Closing a ring triggers a short flourish plus a light haptic [Observed] | Completion is marked once, clearly | Matching completion beat: CONFIRM + title swap |
| HIG: rings only ever mean Move/Exercise/Stand, never decoration, never restyled [Spec] | A visual mark with one fixed meaning becomes trustworthy | Route line and stop size only ever encode match strength; never decorative |

---

## 3. Haptics map for PathFinder

Use `ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.X)` (in `androidx.core` 1.13.1, already in the
build). It needs no VIBRATE permission, follows the user's touch-feedback setting, and applies these fallbacks
automatically [Source: `HapticFeedbackConstantsCompat.getFeedbackConstantOrFallback`]:
API < 34: TOGGLE_ON, SEGMENT_TICK, GESTURE_THRESHOLD_ACTIVATE -> CONTEXT_CLICK; TOGGLE_OFF, SEGMENT_FREQUENT_TICK,
GESTURE_THRESHOLD_DEACTIVATE -> CLOCK_TICK; DRAG_START -> LONG_PRESS. API < 30: CONFIRM, GESTURE_START -> VIRTUAL_KEY;
REJECT -> LONG_PRESS; GESTURE_END -> CONTEXT_CLICK. API < 27: TEXT_HANDLE_MOVE, KEYBOARD_RELEASE -> none.

| Interaction | Screen | Constant | Added in API | What runs on API 24-33 | Note |
|---|---|---|---|---|---|
| Skill chip selected | Skills | TOGGLE_ON | 34 | CONTEXT_CLICK (23) | Fire together with `select.pop` |
| Skill chip deselected; chip removed from "Your picks" tray | Skills | TOGGLE_OFF | 34 | CLOCK_TICK (21) | Lighter than ON by design |
| Segmented tab changed (Languages / Databases / ...) | Skills | SEGMENT_TICK | 34 | CONTEXT_CLICK | Not on programmatic changes |
| Third skill picked, "Find my matches" becomes enabled | Skills | none extra | - | - | The chip already ticked; the button "wakes" visually (idea 11) |
| Education option chosen | About | SEGMENT_TICK | 34 | CONTEXT_CLICK | Replaces CLOCK_TICK |
| Years + / - single tap; quick pick (0, 1, 2, 3, 5, 10+) | About | SEGMENT_TICK | 34 | CONTEXT_CLICK | |
| Years + / - held (auto-repeat) | About | SEGMENT_FREQUENT_TICK | 34 | CLOCK_TICK | Very subtle by design; repeat every 100 ms after 400 ms |
| Years at 0 or 50 | About | none | - | - | Disable the button at the limit instead of buzzing |
| Matching finished, results ready | Matching | CONFIRM | 30 | VIRTUAL_KEY (5) | Already done manually in `Ui.confirm()`; switch to compat |
| Matching failed (offline or server error) | Matching | REJECT | 30 | LONG_PRESS (3) | LONG_PRESS is a heavier buzz: skip haptics below API 30 for this case |
| Match row expanded / collapsed | Matches | CLOCK_TICK | 21 | same | Subtle; used tens of times, keep it light |
| Save family on / off | Family | TOGGLE_ON / TOGGLE_OFF | 34 | CONTEXT_CLICK / CLOCK_TICK | Replaces CONFIRM, which over-states a toggle |
| "Yes, it fits"; a "What feels off?" reason chosen | Family | CONFIRM | 30 | VIRTUAL_KEY | Feedback recorded |
| "Not really" (opens reasons); "Change my answer" | Family | CLOCK_TICK | 21 | same | Not REJECT: this is valid input, not an error |
| Share summary | Family | none | - | - | System share sheet takes over |
| Bottom nav tab, back gesture, primary "Continue" buttons | all | none | - | - | System handles back; navigation is frequent; the screen change is the feedback |

Do not use `Vibrator.vibrate(long)` or one-shot effects (buzzy on cheap actuators). Composition primitives
(`PRIMITIVE_CLICK`/`TICK`/`QUICK_RISE`/`SLOW_RISE`/`QUICK_FALL` API 30; `LOW_TICK`/`THUD`/`SPIN` API 31) have no automatic
fallback and need the VIBRATE permission; not worth it for PathFinder.

---

## 4. Material 3 Expressive for XML Views: availability as of 13 Oct 2026

| MDC-Android version | Date | What it adds that matters here | Status |
|---|---|---|---|
| 1.12.0 (in PathFinder now) | 2 May 2024 | M3 easing/duration attrs (since 1.6); predictive-back seeking for `MaterialSharedAxis`, `MaterialFadeThrough`, `MaterialFade`, `MaterialElevationScale`; `indicatorTrackGapSize`, `trackStopIndicatorSize` on progress indicators | stable |
| 1.13.0 | 3 Sep 2025 | Spring theme attrs `motionSpringFast/Default/Slow` + `Spatial/Effects` (standard values) and `MotionUtils.resolveThemeSpringForce`; `LoadingIndicator` (`Widget.Material3.LoadingIndicator`, `.Contained`); `MaterialButtonGroup` (+ `.Connected`), `MaterialSplitButton`, `DockedToolbarLayout`, `FloatingToolbarLayout`; `MaterialShapes` (35 M3 shapes, via `androidx.graphics:graphics-shapes` 1.0.1); public wave attrs (`wavelength`, `waveAmplitude`, `waveSpeed`); `dynamicanimation` 1.1.0. Expressive themes were moved out to 1.14 | stable |
| **1.14.0** | **13 May 2026** | `Theme.Material3Expressive.*` incl. `Theme.Material3Expressive.DayNight.NoActionBar` (expressive springs 800/0.6, 380/0.8, 200/0.8); `Widget.Material3Expressive.*` styles for Button (5 sizes, shape morph on press and selection), IconButton, ButtonGroup, FAB, Top app bar, BottomNavigationView, NavigationRail, Search, Slider, Linear/CircularProgressIndicator (+ `.Wavy`); emphasized typescale (`textAppearance*Emphasized`); expressive lists. minSdk 23 | **stable; newest release on Google Maven** (no 1.15 alpha yet) |

Notes that change the plan:
- m3.material.io lists the physics system for Views as "available, not added to components": in Views the springs are
  theme values for your own animations; most components do not yet run on them (Compose has 21 that do).
- The `.Wavy` progress styles and the `Motion.Material3.Spring.Expressive.*` styles are **not public** in the AAR, but the
  attributes are. Under a plain Material3 theme you can still set `app:waveAmplitude="3dp" app:wavelength="40dp"
  app:wavelengthIndeterminate="20dp"` and define your own spring styles with the public `stiffness` / `damping` attrs.
- `LoadingIndicator` works under `Theme.Material3` (no Expressive theme needed) from 1.13.0.

What adoption takes for PathFinder (checked against AAR metadata):
1. Bump `com.google.android.material:material` 1.12.0 -> 1.14.0. Requirements: minSdk 23 (app 24), compileSdk 35 via
   transitive `androidx.core` 1.16.0 (app 35), AGP 8.6.0+ (app 8.7.3). Also align `core-ktx` to 1.16.0 explicitly.
2. MDC is built with non-transitive R classes since 1.13.0: reference its attrs in Kotlin as
   `com.google.android.material.R.attr.motionSpringFastSpatial`.
3. Optional, separate step: change `Base.Theme.PathFinder` parent from `Theme.Material3.DayNight.NoActionBar` to
   `Theme.Material3Expressive.DayNight.NoActionBar`. This swaps default button, bottom nav, progress, toolbar and search
   styles and the `colorOn*Container` palette. PathFinder's own `Widget.PF.*` styles and colour tokens keep most of the
   look, but every screen needs a light and dark visual pass at 100% and 130% text size before shipping.

Recommendation: do step 1 and 2 now (gains springs, `LoadingIndicator`, `MaterialShapes`, wave attrs, newer
`dynamicanimation`). Defer step 3: PathFinder's spec already fixes button radii, type and colours, so the Expressive
theme would mainly add restyling risk. Take the expressive spring values as PathFinder constants instead.

---

## 5. The 15 highest-value motion ideas for PathFinder (ranked)

Purpose key: **F** feedback, **S** state, **C** continuity, **A** one authored focal moment.

1. **Predictive back on every stacked screen** (C)
   - Screen: About, Skills, Matching, Family, Profile. Trigger: back gesture, back button, forward navigation.
   - What moves: whole screens with `MaterialSharedAxis(X)`: 30 dp slide plus fade-through, 450 ms emphasized; during a back
     swipe the system scales the outgoing screen toward 90% with an 8 dp gap and seeks the transition.
   - Values/impl: add `android:enableOnBackInvokedCallback="true"` to `<application>`; set the four transitions in each
     fragment's `onCreate`; delete the `res/anim` attributes from the nav actions (Animation cannot be seeked). No new deps.
   - Why: platform correctness (forced at targetSdk 36), and users can peek before committing.
   - Reduced motion: transitions cut; the gesture still navigates.

2. **Honest Matching progress on a mini route** (S)
   - Screen: Matching. Trigger: run starts; each real phase completes.
   - What moves: a dot travels along a short line between the three step stops (spring 380/0.8); each finished stop pops
     to a green check (`select.pop`); the skeleton below sweeps left to right (1.2 s linear).
   - Values: phases map to real work (build features, model call, rank and save). Minimum dwell 400 ms per phase, applied
     only when the real phase was faster; no padding after the last phase except a 300 ms completion beat. If the model
     call passes 1 s (remote model), show `LoadingIndicator` (48 dp, `pf_accent`) in the current stop.
   - Done: CONFIRM, title cross-fades (200 ms), "See my matches" rises 16 dp (360 ms emphasized decelerate).
   - Why: matches the labour-illusion evidence without inventing work (fits the project's honesty rules); fixes the
     Citymapper-style "progress lags reality" and "no completion signal" failures.
   - Reduced motion: steps switch instantly, skeleton static, live region announces "Step 2 of 3: Comparing with developers".

3. **Matches reveal synced to the line** (A)
   - Screen: Matches. Trigger: first view after a run (not on tab return).
   - What moves: closest-match card visible at 0 ms with its % counting up from 0 over 600 ms (`number.count`); trunk grows
     800 ms; each stop pops (800/0.6, from scale 0.6) at the moment the trunk tip passes it; its row slides 12 dp in
     300 ms; the note fades last.
   - Why: the one authored moment of the app; the data (stop size, %) drives it like Wrapped. Event-synced pops fix the
     current timer-based pops that can lead or lag the trunk.
   - Reduced motion: final layout and final % immediately.

4. **Semantic haptics through the compat API** (F)
   - Screens: all. Trigger and constants: section 3. Swap `tick()`/`confirm()` internals to
     `ViewCompat.performHapticFeedback` with TOGGLE_ON/OFF, SEGMENT_TICK, SEGMENT_FREQUENT_TICK, CONFIRM, REJECT.
   - Why: meaning-specific feedback at zero visual cost; system-consistent; automatic fallbacks to API 24.
   - Reduced motion: unaffected (separate system setting, which the API already respects).

5. **Chip toggle with an interruptible spring, plus tray choreography** (F, C)
   - Screen: Skills. Trigger: chip tap; tray chip removal.
   - What moves: chip scale 0.92 to 1 on spring 800/0.6 (about 9% overshoot vs the current Overshoot(2.4) at about 18%);
     fill colour 150 ms; check icon scales 0.6 to 1 with fade. A new pick enters the tray from the right (16 dp, 200 ms
     emphasized decelerate); a removed pick shrinks to 0.92 and fades in 150 ms; neighbours close the gap with
     `ChangeBounds` 250 ms.
   - Why: rapid tapping retargets instead of restarting; the tray shows where picks go (spatial consistency).
   - Reduced motion: instant state; TOGGLE haptics still fire.

6. **Expand-in-place match rows, one open at a time** (S, C)
   - Screen: Matches. Trigger: tap a row.
   - What moves: height via `ChangeBounds` 300 ms emphasized; the previously open row collapses at the same time but
     faster (200 ms accelerate); chevron rotates 200 ms; content items rise 8 dp with 30 ms stagger; the row's stop grows
     to the haloed size (spring 380/0.8).
   - Why: Google Maps "N stops" and Things 3 pattern: detail without leaving the route; the stop growing ties it to the motif.
   - Reduced motion: instant expand; state announced "expanded/collapsed".

7. **Container transform from closest-match card to Career family hero** (C)
   - Screens: Matches to Family. Trigger: "Explore this route".
   - What moves: the primary-filled card grows into the primary hero (500 ms enter, 400 ms return, emphasized); content
     cross-fades in the first 25%; transparent scrim.
   - Why: Airbnb-style object continuity; the same blue surface becomes the next screen. Trade-off: no predictive preview
     for this one transition (not seekable); the other rows keep shared axis.
   - Reduced motion: cut.

8. **Years stepper as an odometer** (F, S)
   - Screen: About. Trigger: +/-, hold, quick picks.
   - What moves: the number rolls up for + and down for - (200 ms emphasized decelerate, 12 dp travel, outgoing digit
     exits in 150 ms); holding auto-repeats after 400 ms at 100 ms intervals with SEGMENT_FREQUENT_TICK; a quick pick
     counts to its value in 250 ms; +/- disables at 0 and 50.
   - Why: direction of change is visible; bounds are communicated without an error buzz.
   - Reduced motion: value swaps instantly.

9. **Save toggle that confirms where the item went** (F, S)
   - Screen: Family hero. Trigger: Save / Saved.
   - What moves: bookmark icon outline to filled with `select.pop`; label cross-fades "Save" to "Saved" (150 ms);
     the line "Saved. It will be in Saved, even offline." rises 8 dp (250 ms). TOGGLE_ON / TOGGLE_OFF.
   - Why: state change plus a pointer to its destination (offline promise).
   - Reduced motion: instant swap; live region reads the confirmation.

10. **Segmented tabs with a sliding indicator** (F, S)
    - Screen: Skills. Trigger: tab tap.
    - What moves: indicator pill slides to the new tab on spring 1400/0.9 (about 140 ms); pressed segment widens slightly
      (button-group style, up to 15%); chip grid fades through (outgoing 90 ms, incoming 150 ms); "n picked" number rolls.
    - Why: the indicator travelling explains which tab is active better than a colour swap.
    - Reduced motion: indicator jumps; content swaps.

11. **"Find my matches" wakes up at the third pick** (S)
    - Screen: Skills footer. Trigger: picks go from 2 to 3 (and back).
    - What moves: disabled to enabled colours over 150 ms (`effects.fast`), one scale 0.98 to 1 spring settle, hint text
      cross-fades to "3 skills picked. Add more for a sharper match." (live region).
    - Why: the unlock moment is noticed without an extra haptic or popup (Duolingo's "always moving forward" idea).
    - Reduced motion: colour and text change instantly.

12. **Offline banner and disabled actions** (S)
    - Screen: Saved. Trigger: connectivity lost or restored.
    - What moves: banner slides down 250 ms emphasized decelerate; leaves upward in 200 ms accelerate; "Update my skills"
      fades between enabled and disabled in 150 ms with its helper text.
    - Why: system status that is noticed but not alarming; the slide gives the change a direction.
    - Reduced motion: appears and disappears instantly; announced.

13. **"How your matches moved" timeline replay** (S, C)
    - Screen: Saved. Trigger: first time a new run appears in the timeline.
    - What moves: the family that moved slides from its old rank to its new one (400 ms emphasized) and its stop recolours
      (150 ms), like Transit's lines re-centring when toggled; played once per new run.
    - Why: shows change rather than asking the user to compare two lists.
    - Reduced motion: final order with the existing change sentence.

14. **Welcome intro you can skip, and a faster CTA** (A)
    - Screen: Welcome (first launch only). Trigger: screen shown.
    - What moves: keep the three-route stroke draw (120 ms stagger) and end-stop pops (800/0.6); bring "Build my profile"
      in by about 900 ms instead of 1,400-1,780 ms; any touch completes the intro instantly.
    - Why: the intro is rare, so delight is allowed, but it must never block the first action.
    - Reduced motion: static route map (already implemented).

15. **Feedback flow that changes shape, not screens** (F, S)
    - Screen: Family "Does this match feel right?". Trigger: Yes / Not really / a reason / Change my answer.
    - What moves: chosen button fills (150 ms) while the other fades out (150 ms); reasons expand in place (300 ms
      emphasized, 30 ms stagger); thanks message cross-fades (200 ms); CONFIRM on Yes and on a reason.
    - Why: the answer is visibly recorded where it was given; supports the Phase 2 evaluation data quality.
    - Reduced motion: instant; live region confirms "Thanks, your answer is saved".

---

## Appendix A. Craft rules distilled (with sources)

- **Material easing pairs [Spec]:** emphasized 500 ms (start and end on screen), emphasized decelerate 400 ms (enter),
  emphasized accelerate 200 ms (exit); standard 300 / 250 / 200 ms. Duration grows with the area covered; exits are
  shorter because they need less attention. M3 now says products should migrate to springs; curves remain for transitions.
- **Emil Kowalski [Writing]:** UI motion under about 300 ms; press scale 0.95-0.98 (0.97 typical), 100-160 ms; never
  ease-in for UI; never scale from 0 (start 0.9+ with opacity); origin-aware scaling; stagger 30-80 ms and never block
  input; remove animation from actions done hundreds of times a day; enter slow, exit fast; springs keep velocity when
  interrupted; reduced motion means fewer and gentler, not necessarily none.
- **Rauno Freiberg, Invisible details [Writing]:** kinetic gestures keep their momentum; everything interruptible;
  actions return to where they came from; feedback starts immediately rather than at a threshold; light actions can fire
  mid-gesture, destructive ones only at gesture end; frequent interactions get minimal or no animation.
- **Apple WWDC18 Designing Fluid Interfaces [Spec]:** start tuning springs at 100% damping (no overshoot); add overshoot
  only when the driving gesture had momentum (Music: tap to open = 100%, swipe to dismiss = 80%); symmetric enter/exit
  paths; one-to-one tracking; motion should grow from the source toward the final state.
- **Apple WWDC23 Animate with springs [Spec]:** describe springs by duration + bounce; bounce 0 is smooth, about 0.15
  feels brisk, about 0.3 is noticeably bouncy, above 0.4 looks exaggerated; stiffness = (2 pi / duration)^2 and damping
  ratio = 1 - bounce, so Android `SpringForce` can take Apple-style values directly. Example: 0.35 s, bounce 0.15 gives
  stiffness 322, damping 0.85 (about 250 ms settle).
- **UX in Motion manifesto (Willenskomer) [Writing]:** motion is justified by four usability jobs: expectation,
  continuity, narrative and relationship; Disney's slow-in/slow-out, follow-through and staging translate into easing,
  slight settle after arrival, and one focal action at a time.
- **Android SpringForce presets [Source]:** stiffness high 10000, medium 1500, low 200, very low 50; damping ratios 0.2,
  0.5, 0.75, 1.0. M3 tokens sit between these presets and are the better reference.

## Appendix B. Waiting and reveal evidence

- **Thresholds [Spec, Research]:** no indicator under 200 ms; loading indicator 200 ms - 5 s; progress indicator over 5 s
  (M3). Nielsen's limits: 0.1 s feels instant, 1 s keeps flow, 10 s keeps attention. NN/g: skeletons and spinners for
  waits under 10 s, progress bars above.
- **Skeletons vs spinners [Research]:** mixed results. Viget (2017) found skeletons perceived slower than spinners in an
  unfamiliar UI; Mejtoft et al. (2018, ECCE) found no significant difference; Chung (2018, n=80) found skeletons slightly
  faster on mobile, with left-to-right shimmer beating opacity pulsing and slow steady motion beating fast motion.
  PathFinder's skeleton previews a layout the user is about to see, which is the favourable case; switch the pulse to a slow sweep.
- **Progress bar perception [Research]:** Harrison et al. (UIST 2007; 2010) showed progress that speeds up toward the end,
  and ribbing moving against the fill direction, feel faster at the same real duration.
- **Labour illusion [Research]:** Buell and Norton (Management Science, 2011): showing the work being done raised
  perceived value, even when the wait was longer. Use it by narrating real phases, never by adding fake time.
- **Reveal choreography:** build anticipation with order, not delay: the most important item first (closest match),
  supporting items in sequence, the explanation last; total under about 1.2 s; skippable.

## Appendix C. Current PathFinder motion: what the code shows (13 Oct 2026, branch ui-polish)

- `navigation/*.xml` actions use `@anim/slide_*` and `@anim/fade_*` (Animation, 120-280 ms): not seekable by predictive
  back. Manifest has no `enableOnBackInvokedCallback`. No legacy `onBackPressed` overrides, so opting in is safe.
- `AppViewModel.runMatching()`: `delay(600)` before the model call and `delay(500)` after it; steps 1 and 3 are timers.
- `MatchesFragment`: trunk 1100 ms EaseInOut; stops pop on fixed delays (150 + i x 120 ms) with `OvershootInterpolator(2.2)`
  from scale 0.4 (about 15% overshoot of the travel, peak about 1.09); rows slide 12 dp, 350 ms.
- `Ui.pop()`: `OvershootInterpolator(2.4)`, 260 ms from 0.92 (about 18% overshoot of the travel). Not interruptible.
- `WelcomeFragment`: CTA starts rising at 1,400 ms and finishes about 1,780 ms.
- `MatchingFragment`: skeleton alpha pulse 1.0 to 0.45, 900 ms, infinite reverse.
- Haptics: CLOCK_TICK for all selections; CONFIRM (API 30+) or VIRTUAL_KEY for commits; Save uses CONFIRM.
- Press feedback: 0.97 / 0.985, 110 ms in, 180 ms out with fast_out_slow_in: already within best practice.
- `motionEnabled()` gates everything; keep it in front of any future SpringAnimation (API < 33 gap).

## Appendix D. Reference images (`research/motion/`)

- `m3_motion_physics_page.png`: M3 motion physics system page (spring token structure).
- `mdc_loading_indicator.gif`, `mdc_loading_indicator_contained.gif`: MDC LoadingIndicator morph loop.
- `mdc_wavy_progress.gif`: MDC wavy progress indicator.
- `mdc_button_group_expressive.png`: Expressive button groups.
- `transit_go_station_counting.png`: Transit GO station counting header.
- `transit_map_lines_recenter.gif`: Transit lines re-centring and stops recolouring when lines are toggled.
- `duolingo_streak_animation_passes.gif`: Duolingo first-pass vs final streak animation.

## Appendix E. Sources

Material and Android
- M3 motion physics system: https://m3.material.io/styles/motion/overview/how-it-works
- M3 easing and duration: https://m3.material.io/styles/motion/easing-and-duration/applying-easing-and-duration
- M3 loading indicator guidelines: https://m3.material.io/components/loading-indicator/guidelines
- MDC Motion doc: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md
- MDC spring tokens: https://github.com/material-components/material-components-android/blob/master/lib/java/com/google/android/material/motion/res/values/tokens.xml
- MDC Expressive theme base: https://github.com/material-components/material-components-android/blob/master/lib/java/com/google/android/material/theme/res/values/themes_base.xml
- MDC getting started (Expressive themes): https://github.com/material-components/material-components-android/blob/master/docs/getting-started.md
- MDC ProgressIndicator / LoadingIndicator / ButtonGroup / CommonButton docs: https://github.com/material-components/material-components-android/tree/master/docs/components
- MDC releases 1.12.0, 1.13.0, 1.14.0: https://github.com/material-components/material-components-android/releases
- Google Maven MDC versions: https://maven.google.com/web/index.html#com.google.android.material:material
- MDC transition sources (durations, seeking): https://github.com/material-components/material-components-android/tree/master/lib/java/com/google/android/material/transition
- Expressive research summary: https://design.google/library/expressive-material-design-google-research
- Predictive back design: https://developer.android.com/design/ui/mobile/guides/patterns/predictive-back
- Predictive back migration: https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture
- Predictive back in Views: https://developer.android.com/guide/navigation/custom-back/support-animations-views
- Fragment animations and predictive back: https://developer.android.com/guide/fragments/animate
- Android 16 behaviour changes: https://developer.android.com/about/versions/16/behavior-changes-16
- Haptics principles: https://developer.android.com/develop/ui/views/haptics/haptics-principles
- HapticFeedbackConstants: https://developer.android.com/reference/android/view/HapticFeedbackConstants
- HapticFeedbackConstantsCompat source: https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/view/HapticFeedbackConstantsCompat.java
- Custom haptic effects: https://developer.android.com/develop/ui/views/haptics/custom-haptic-effects
- VibrationEffect.Composition: https://developer.android.com/reference/android/os/VibrationEffect.Composition
- dynamicanimation duration-scale source: https://github.com/androidx/androidx/blob/androidx-main/dynamicanimation/dynamicanimation/src/main/java/androidx/dynamicanimation/animation/AnimationHandler.java

Craft writing
- Emil Kowalski, 7 practical animation tips: https://emilkowal.ski/ui/7-practical-animation-tips
- Emil Kowalski, great animations: https://emilkowal.ski/ui/great-animations
- Rauno Freiberg, Invisible details of interaction design: https://rauno.me/craft/interaction-design
- Apple WWDC18 Designing fluid interfaces: https://developer.apple.com/videos/play/wwdc2018/803/
- Apple WWDC23 Animate with springs: https://developer.apple.com/videos/play/wwdc2023/10158/
- Apple HIG Activity rings: https://developer.apple.com/design/human-interface-guidelines/activity-rings
- Willenskomer, UX in Motion manifesto: https://medium.com/ux-in-motion/creating-usability-with-motion-the-ux-in-motion-manifesto-a87a4584ddc

Benchmarks
- Transit 6.0: https://blog.transitapp.com/six-o/
- Transit underground station counting: https://blog.transitapp.com/go-underground/
- Transit auto-generated maps: https://blog.transitapp.com/how-we-built-the-worlds-prettiest-auto-generated-transit-maps-12d0c6fa502f/
- Citymapper critiques (Pratt IxD): https://ixd.prattsi.org/2026/02/design-critique-citymapper-ios-app/ and https://ixd.prattsi.org/2026/09/design-critique-citymapper/
- Google Maps transit status colours: https://support.google.com/maps/answer/6142130
- Moovit Live Directions: https://masstransitmag.com/technology/press-release/12145871/moovit-moovit-adds-live-directions-and-get-off-notifications
- Duolingo streak milestone animation: https://blog.duolingo.com/streak-milestone-design-animation
- Duolingo lesson complete (60fps.design): https://60fps.design/shots/duolingo-anime-lesson-complete-animation
- Duolingo teardown [3rd-party]: https://blakecrosley.com/guides/design/duolingo
- Headspace teardown [3rd-party]: https://blakecrosley.com/guides/design/headspace
- Spotify Wrapped animation engineering: https://engineering.atspotify.com/2024/1/exploring-the-animation-landscape-of-2023-wrapped
- Spotify Wrapped 2025 with Rive: https://rive.app/blog/spotify-used-rive-for-spotify-wrapped-2025
- Monzo haptics feedback thread: https://community.monzo.com/t/option-to-turn-off-vibration-when-swiping-through-card-and-pots/75233
- Airbnb (Google Design): https://design.google/library/airbnb-invites-you-in
- Things 3 review (MacStories): https://www.macstories.net/reviews/things-3-beauty-and-delight-in-a-task-manager/
- Linear mobile: https://linear.app/mobile
- Robinhood Ticker: https://github.com/robinhood/ticker
- Facebook Shimmer: https://github.com/facebook/shimmer-android

Waiting research
- NN/g skeleton screens: https://www.nngroup.com/articles/skeleton-screens/
- Viget skeleton study: https://www.viget.com/articles/a-bone-to-pick-with-skeleton-screens
- Chung, skeleton screens study: https://uxdesign.cc/what-you-should-know-about-skeleton-screens-a820c45a571a
- Mejtoft et al. 2018: https://doi.org/10.1145/3232078.3232086
- Harrison et al., progress bars: https://www.chrisharrison.net/index.php/Research/ProgressBars
- Buell and Norton (2011), The Labor Illusion, Management Science 57(9), 1564-1579: https://doi.org/10.1287/mnsc.1110.1376
