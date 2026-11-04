# PathFinder: motion and micro-interaction tech research (Views, no Compose)

Prepared 13 Oct 2026 against `ui-polish` @ 970430b. The project was read only: nothing was edited, built or committed.
Build baseline: AGP 8.7.3, Gradle 8.9, Kotlin 2.0.21 / KSP 2.0.21-1.0.28, compileSdk/targetSdk 35, minSdk 24.

How to read the versions below: "safe now" means it builds on the current toolchain (compileSdk 35, AGP 8.7.3,
Kotlin 2.0.21). "Latest" is the newest stable version as of October 2026. Most of the latest AndroidX releases need
compileSdk 36 or higher plus a newer AGP, and that is the main upgrade risk before the mid-November deadline.

---

## 0. Short version

1. **Most of this needs no new dependency.** The project already pulls in `androidx.transition:1.5.0` and
   `androidx.dynamicanimation:1.0.0` through Material 1.12.0, plus `androidx.activity:1.8.0`. That is enough for
   MaterialSharedAxis, MaterialFadeThrough and MaterialContainerTransform, predictive back with fragments,
   SpringAnimation, and HapticFeedbackConstantsCompat (core 1.13.1 already has it).
2. **The biggest correctness gap is fragment transitions.** All nav transitions are `R.anim` View Animations.
   Fragments do not support those in predictive back, and the platform `Animation` class never reads the animator
   duration scale, so they probably still play when "Remove animations" is on. Replace them with MaterialSharedAxis
   or MaterialFadeThrough (Animator or Transition based), then add `android:enableOnBackInvokedCallback="true"`.
3. **Bump Material from 1.12.0 to 1.13.0.** It is safe: same AGP 8.7.3, Gradle 8.9 and compileSdk 35 it was built
   with. It brings `motionSpring*` theme springs, `LoadingIndicator`, wavy progress attributes, `MaterialButtonGroup`,
   and dynamicanimation 1.1.0, whose springs honour "Remove animations" on API 33+. Material 1.14.0 (Expressive
   themes) also builds on compileSdk 35 but changes more visuals. Leave it for after the evaluation.
4. **Do not raise compileSdk or Kotlin before the evaluation.** core 1.17+, activity 1.11+ and lifecycle 2.11 need
   compileSdk 36 or 37 and AGP 8.9+ or 9.x.
5. **Skip Lottie, Baseline Profiles and Macrobenchmark this term.** Use `dumpsys gfxinfo` and Perfetto on a real
   low-end phone, using a non-debuggable build.

---

## 1. Current state (what the app does today)

### 1.1 Inventory by motion area

| Area | How it is done today | Where |
|---|---|---|
| Reduced-motion check | `Settings.Global.ANIMATOR_DURATION_SCALE != 0` | `ui/Ui.kt:29-30` |
| Easing | `PathInterpolator` EaseOut (0.23,1,0.32,1) and EaseInOut (0.65,0,0.35,1), mirrored in XML | `ui/Ui.kt:24-26`, `res/interpolator/ease_out.xml`, `ease_in_out.xml` |
| Screen transitions | Navigation actions using `R.anim` tween XML: slide 30% plus alpha (280/220/200 ms), fade 180/120 ms | `res/navigation/nav_graph.xml:8-55`, `res/anim/*.xml` |
| Bottom-nav tab switch | `NavOptions.anim { fade_in / fade_out }` (`R.anim`) | `MainActivity.kt:50-62` |
| Bottom nav show/hide | `navBar.visibility = GONE/VISIBLE` on destination change, no animation | `MainActivity.kt:64-69` |
| Insets / edge-to-edge | `WindowCompat.setDecorFitsSystemWindows(false)`; the root is padded with system bars, or with `max(bars, ime)` when the nav bar is hidden; top padding is dropped for `familyFragment` | `MainActivity.kt:33, 42-46, 85-94` |
| Press feedback | `StateListAnimator` (`R.animator.press_scale`, 0.97, and `press_scale_soft`, 0.985), Animator based, set on every button and chip style; `softPress()` sets the soft variant on cards and rows | `res/animator/press_scale*.xml`, `res/values/styles.xml:117,134,153,168,187,213`, `ui/Ui.kt:51-53` |
| Pop (chip, save) | `View.pop()`: snaps to 0.92, then `ViewPropertyAnimator` to 1 with `OvershootInterpolator(2.4)`, 260 ms | `ui/Ui.kt:33-37`, used at `SkillsFragment.kt:96`, `FamilyFragment.kt:84` |
| Haptics | `tick()` = `CLOCK_TICK` for everything; `confirm()` = `CONFIRM` on 30+, else `VIRTUAL_KEY` | `ui/Ui.kt:40-48` |
| Welcome hero | `AnimatedVectorDrawableCompat` (`avd_route_map.xml`): staggered `trimPathEnd` 0 to 1 (900 ms), stop pops at 800/860/920 ms; labels and steps rise on UI-thread delays (800+i*60, 1060, 1400 ms) | `res/drawable/avd_route_map.xml:7-54`, `WelcomeFragment.kt:20-36` |
| Matches reveal | `doOnPreDraw`, then one `ValueAnimator` grows the trunks' `scaleY` (1100 ms); stops pop and rows slide on fixed delays (150+i*120 and 200+i*120 ms) | `MatchesFragment.kt:49-52, 62-111` |
| Row expand/collapse | `notifyItemChanged(pos, PAYLOAD_TOGGLE)` with the default `DefaultItemAnimator`; `details` switches GONE/VISIBLE in one frame, its children fade in staggered, chevron rotates | `MatchesAdapter.kt:153-165, 170-193` |
| Feedback card | `TransitionManager.beginDelayedTransition(scrollContent, AutoTransition 200 ms)` | `FamilyFragment.kt:178-182` |
| Years number | Incoming number slides in by 12dp and fades; `animate().cancel()` on each tap | `AboutFragment.kt:94-106` |
| Matching progress | `LinearProgressIndicator.setProgressCompat(step, motionEnabled)`; skeleton alpha pulse as an infinite `ObjectAnimator` | `MatchingFragment.kt:44-51, 75` |
| Skills search footer | Footer becomes `isVisible = false` while the IME is visible, with no animation | `SkillsFragment.kt:71-74` |
| Splash | Platform Android 12+ attributes only, with a static vector icon; no `core-splashscreen` | `res/values-v31/themes.xml:5-7`, `res/drawable/splash_icon.xml` |
| Tabular figures | `fontFeatureSettings="tnum"` on `PF.Number` (Space Grotesk), years value, and segment count (DM Sans) | `res/values/styles.xml:33`, `layout/fragment_about.xml:87`, `layout/view_segment.xml:34` |
| Predictive back | Not opted in (no `android:enableOnBackInvokedCallback`) | `AndroidManifest.xml:7-14` |

### 1.2 Weaknesses found (ranked)

**W1. Fragment transitions are `R.anim` tweens (high).** The Fragment docs list `Animation` (`R.anim`) as
unsupported for predictive back; only `Animator` and AndroidX `Transition` 1.5.0+ work. AOSP
`android.view.animation.Animation` never reads the animator duration scale. So these slides and fades are not gated
by `motionEnabled()`, and they very likely still play when the user turns on "Remove animations". Check this on a
device. They also cannot be interrupted or seeked. Locations: `nav_graph.xml:8-55`, `MainActivity.kt:55-58`.

**W2. Nav-bar visibility and top padding change on the first frame of a transition (high, visible jank).** These
switches happen in `addOnDestinationChangedListener` (`MainActivity.kt:64-69`, `91-93`):
- `navBar` goes GONE, so the nav host grows.
- `fullBleed` drops the root's top padding for Family.

Both happen while the outgoing fragment is still animating. Matches jumps up by the status-bar height and resizes
when Family slides in, and the reverse happens on back.

**W3. Two animators fight over `scaleX/Y` on chips (medium).** Chips have `stateListAnimator = press_scale`
(release animates back to 1 over 180 ms). On check, `pop()` (`Ui.kt:33-37`) snaps scale to 0.92 and starts a
`ViewPropertyAnimator`. Both write the same property on the same frames, which causes jitter and a visible jump from
about 0.97 to 0.92. A single spring per view fixes this.

**W4. Matches reveal is not tied to the line (medium).** Stops pop on fixed delays (`MatchesFragment.kt:97-101`).
The trunk grows by distance with `EaseInOut` over variable row heights. So a stop can pop before or after the line
reaches it.

**W5. Welcome drift (low to medium).** The AVD runs on the RenderThread on API 25+, while labels and steps use
UI-thread delays (`WelcomeFragment.kt:29-36`). The platform docs say a RenderThread AVD "cannot be precisely
coordinated" with UI-thread animations, so a first-frame stall shifts them apart.

**W6. Returning users briefly see Welcome (medium).** The Welcome screen inflates and starts its AVD. Matches is
navigated to only after an async Room read (`MainActivity.kt:72-81`, `AppViewModel.kt:48-61`).

**W7. Row expand jumps (medium).** In `MatchesAdapter.kt:172` the card height snaps; `DefaultItemAnimator` only
slides the rows below. On collapse, the details disappear before the rows below slide up.
`submit()` uses `notifyDataSetChanged()` (`MatchesAdapter.kt:51`), so there is never any insert or remove motion.

**W8. Keyboard (medium).** The footer vanishes in one frame. The root bottom padding also jumps from bars to IME
height in one frame. On API 30+ that means the layout jumps to the end state while the keyboard is still sliding.
Locations: `SkillsFragment.kt:71-74`, `MainActivity.kt:88-93`.

**W9. Chip rebuild on every keystroke (low to medium).** Every keystroke or tab change runs `removeAllViews()` and
re-inflates up to 45 Material `Chip`s (`SkillsFragment.kt:87-101`; picks at `138-153`). This risks dropped frames
while typing on low-end phones, and the content swaps with no transition.

**W10. One haptic for everything (low).** `CLOCK_TICK` is used for chip on and off, segments, stepper, radio, row
expand and pick removal. `confirm()` is used for both save and unsave. API 34 has semantic constants, and the compat
library maps them down to API 24 for free.

**W11. `tnum` does nothing on DM Sans (low).** The bundled `dm_sans_*.ttf` files have no `tnum` GSUB feature (checked
with fontTools), and their digits are proportional (0 = 684 units, 1 = 312). `view_segment.xml:34` ("3 picked") has
no effect. Space Grotesk does have `tnum`, so the percentage and years figures are fine.

**W12. Minor issues (low).**
- The infinite skeleton pulse keeps running while the app is stopped (`MatchingFragment.kt:44-51`; it is cancelled
  only in `onDestroyView`).
- The "matching done" `confirm()` haptic can fire again after a configuration change.
- `motionEnabled()` uses a settings read where `ValueAnimator.areAnimatorsEnabled()` (API 26+) is the platform API.

**What is already good:**
- Press feedback is Animator based, so it is interruptible and honours the duration scale.
- Most decorative motion is gated by `motionEnabled()`.
- The trunk uses `scaleY`, a cheap RenderNode transform with no re-layout.
- Rows announce "Expanded" or "Collapsed" through `setStateDescription`.
- Live regions are used for hints.
- The Welcome AVD falls back to a static drawable.

---

## 2. Topics a to l

### a. Material Components for Android (Views) and M3 Expressive

**Versions**
- **Latest stable: `com.google.android.material:material:1.14.0`** (13 May 2026). minSdk 23, built with compileSdk 35,
  AGP 8.11.1 and Gradle 8.13. It pulls core 1.16.0, constraintlayout 2.2.1, dynamicanimation 1.1.0, transition 1.5.0
  and graphics-shapes 1.0.1. There is no 1.15 yet; Google Maven metadata was last updated 13 May 2026.
- **1.13.0** (3 Sep 2025): minSdk 21, compileSdk 35, built with AGP 8.7.3 and Gradle 8.9, the project's exact
  toolchain. It added `LoadingIndicator`, `MaterialButtonGroup`, `MaterialSplitButton`, `FloatingToolbarLayout` and
  `DockedToolbarLayout`, theme springs, and wave attributes on progress indicators. The release notes say
  "Material 3 Expressive has moved to the 1.14.0 versions".
- **compileSdk 35 is enough** for both 1.13.0 and 1.14.0. compileSdk 36 is not needed.

**Expressive themes (1.14.0)**
- `Theme.Material3Expressive.{Light|Dark|DayNight}[.NoActionBar]`
- `Theme.Material3Expressive.DynamicColors.*`
- Styles: `Widget.Material3Expressive.LinearProgressIndicator.Wavy`, `Widget.Material3Expressive.CircularProgressIndicator.Wavy`,
  expressive Button, IconButton, ButtonGroup, FAB, TopAppBar, BottomNavigationView, Search and Slider styles.
- 1.14.0 also adds an "Emphasized" type scale, and expressive buttons morph shape when pressed or selected.

**Theme springs (1.13.0+)**
- Attributes: `?attr/motionSpringFastSpatial`, `motionSpringFastEffects`, `motionSpringDefaultSpatial`,
  `motionSpringDefaultEffects`, `motionSpringSlowSpatial`, `motionSpringSlowEffects`.
- Resolve them with `MotionUtils.resolveThemeSpringForce(context, attr, defStyleRes)`, which returns a `SpringForce`.

Token values from `motion/res/values/tokens.xml`:

| Spring | Standard (damping / stiffness) | Expressive (damping / stiffness) |
|---|---|---|
| Fast spatial | 0.9 / 1400 | 0.6 / 800 |
| Default spatial | 0.9 / 700 | 0.8 / 380 |
| Slow spatial | 0.9 / 300 | 0.8 / 200 |
| Fast effects | 1.0 / 3800 | 1.0 / 3800 |
| Default effects | 1.0 / 1600 | 1.0 / 1600 |
| Slow effects | 1.0 / 800 | 1.0 / 800 |

Fallback styles: `Motion.Material3.Spring.Standard.Fast.Spatial`, ... and `Motion.Material3.Spring.Expressive.*`.

**Components**
- **`LoadingIndicator`** (`com.google.android.material.loadingindicator.LoadingIndicator`): morphing-shape
  indeterminate loader. Styles `Widget.Material3.LoadingIndicator` and `.Contained`. Attributes `indicatorColor`,
  `containerColor`, `indicatorSize` (38dp), `showDelay`, `minHideDelay`. 1.14 shows a static drawable when animations
  are off.
- **Wavy progress**: `app:waveAmplitude`, `app:wavelength`, `app:wavelengthDeterminate`, `app:wavelengthIndeterminate`,
  `app:waveSpeed`, and `waveAmplitudeRampProgressMin/Max`. Also `indicatorTrackGapSize` and `trackStopIndicatorSize`.
  `setProgressCompat(p, true)` animates with a spring.
- **`MaterialButtonGroup`**: styles `Widget.Material3.MaterialButtonGroup` and `.Connected`. `app:innerCornerSize`,
  `android:spacing`, `app:childSizeChange` (default "15% in pressed"), `app:overflowMode`.

**Minimum API and fallback.** Material runs on API 24 either way: 1.13 needs minSdk 21, 1.14 needs minSdk 23.

**Snippet.** A theme spring driving your own animation:
```kotlin
// Material 1.13+. nonTransitiveRClass=true, so reference Material's R explicitly.
val press: SpringForce = MotionUtils.resolveThemeSpringForce(
    requireContext(),
    com.google.android.material.R.attr.motionSpringFastSpatial,
    com.google.android.material.R.style.Motion_Material3_Spring_Standard_Fast_Spatial
)
```
```xml
<!-- Matching screen: wavy determinate bar (1.13 attrs on the M3 base style) -->
<com.google.android.material.progressindicator.LinearProgressIndicator
    android:id="@+id/progress" android:layout_width="match_parent" android:layout_height="wrap_content"
    android:max="3" app:indicatorColor="@color/pf_accent" app:trackColor="@color/pf_soft"
    app:waveAmplitude="3dp" app:wavelengthDeterminate="24dp" />
```

**Pitfalls**
- Switching `Base.Theme.PathFinder` to `Theme.Material3Expressive.DayNight.NoActionBar` changes every
  component you have not restyled: bottom nav, shapes, and possibly type. The app overrides buttons, chips and
  fields, but plan for a full visual regression pass at 100% and 130% text, light and dark.
- Expressive buttons do their own pressed-shape morph. Do not stack the `press_scale` StateListAnimator on top.
- 1.14 raises Material's minSdk to 23 and forces core 1.16.0, which uses JSpecify annotations. Kotlin 2.0.21 reports
  JSpecify problems as warnings only, so the build does not break.

### b. Predictive back with Fragments and Navigation

**Requirements** (Fragment docs and the predictive-back codelab):
- Fragment 1.7.0+ and Transition 1.5.0+. The project has fragment 1.8.5 and transition 1.5.0 through Material.
- Activity 1.8.0+ for `OnBackPressedCallback.handleOnBackStarted/Progressed/Cancelled` and `BackEventCompat`. The
  project has 1.8.0 through Material.
- Navigation's `FragmentNavigator` already implements `onBackStackChangeStarted`, so nav-graph fragments work.
  Recommended: fragment 1.8.9 (several predictive-back crash and animation fixes) and navigation 2.8.9.

**Support table** (Fragment docs):

| System | Resource | Predictive back |
|---|---|---|
| `Animation` | `R.anim` | No |
| Framework `Transition` | `R.transition` | No |
| `Animator` | `R.animator` | Yes |
| AndroidX `Transition` 1.5.0+ | `R.transition` | Yes |

Supported fragment APIs: `setCustomAnimations` (Animator only), `setEnter/Exit/Reenter/ReturnTransition` and
`setSharedElementEnter/ReturnTransition`.

**Material transitions**
- `MaterialSharedAxis`, `MaterialFadeThrough`, `MaterialFade` and `MaterialElevationScale` extend `MaterialVisibility`,
  which overrides `isSeekingSupported() = true`. They scrub with the gesture.
- **`MaterialContainerTransform` does not override `isSeekingSupported`**, so it is not seekable. It plays after the
  gesture commits.

**Opt-in**
- Add `android:enableOnBackInvokedCallback="true"` on `<application>` or `<activity>`.
- On Android 15+ (API 35), opted-in apps get back-to-home, cross-activity and cross-task animations without the
  developer option.
- In-app fragment previews need Android 14+ devices. Older devices just play the transition normally.
- Apps that **target** API 36 are opted in by default. For them, `Activity.onBackPressed()` is not called and
  `KEYCODE_BACK` is not dispatched. PathFinder already uses `onBackPressedDispatcher` (`Ui.kt:93`), so that is safe.

**Minimum API and fallback.** The manifest attribute is ignored below API 33. On API 24 to 33, transitions play on
commit as usual.

**Snippet**
```xml
<application android:enableOnBackInvokedCallback="true" ... >
```
```kotlin
// One helper; call from onCreate() of Welcome/About/Skills/Matching/Family.
fun Fragment.sharedAxisX(ms: Long = 300) {
    if (!requireContext().motionEnabled()) return            // no transitions at all when motion is off
    enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, true).setDuration(ms)
    exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, true).setDuration(ms)
    returnTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).setDuration(ms)
    reenterTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).setDuration(ms)
}
// Matches and Saved (bottom-nav peers): enterTransition = MaterialFadeThrough(), exitTransition = MaterialFadeThrough()
```
Then **delete** `app:enterAnim/exitAnim/popEnterAnim/popExitAnim` from those nav actions and the `anim {}` block in
`MainActivity.kt:55-58`. If both are present, the anim and the transition fight.

The minimal alternative is to keep nav-graph animations but rewrite them as `res/animator/*.xml` (`objectAnimator`
on `translationX` and `alpha`). Animator values are in px or dimen, not percent: use `android:valueFrom="@dimen/pf_slide"`
with `valueType="floatType"`.

**Pitfalls**
- Set fragment transitions in `onCreate`, not `onViewCreated`.
- Transitions animate the fragment root. Keep the roots transparent over the activity's `pf_bg`, as they are now.
- Fix W2 first (move the top inset and the bottom-nav show/hide into the fragments, or overlay the nav bar).
  Otherwise the outgoing screen still jumps on frame 1, and during a predictive-back scrub that jump is held on
  screen for as long as the gesture lasts.
- `MaterialSharedAxis` defaults to `motionDurationLong1` (450 ms) with emphasized easing. 300 ms fits better with
  the 220 to 280 ms used today.
- If one transition in a pair is not seekable (for example a container transform), the whole pop is not scrubbed.

### c. Container transform: Matches row (RecyclerView) to Family hero

**API.** `MaterialContainerTransform` (Material, already present), `FragmentNavigatorExtras` (navigation-fragment),
`postponeEnterTransition()` and `startPostponedEnterTransition()`.

**Minimum API and fallback.** API 21+. With motion off, skip setting the transitions and navigate normally.

**Snippet**
```kotlin
// MatchesAdapter.TopVH/OtherVH.bind(): unique name per row, never in XML.
ViewCompat.setTransitionName(b.card, "family_${rec.label}")
b.card.setOnClickListener { onOpen(rec.label, b.card) }

// MatchesFragment
val extras = FragmentNavigatorExtras(card to "family_${label}")
findNavController().navigate(R.id.toFamily, bundleOf("family" to label), null, extras)
exitTransition = MaterialElevationScale(false); reenterTransition = MaterialElevationScale(true)
postponeEnterTransition()                                  // needed for the RETURN transition
(view.parent as ViewGroup).doOnPreDraw { startPostponedEnterTransition() }   // after adapter.submit()

// FamilyFragment.onCreate
sharedElementEnterTransition = MaterialContainerTransform().apply {
    drawingViewId = R.id.nav_host                            // draw above both fragments
    scrimColor = Color.TRANSPARENT
    setAllContainerColors(requireContext().getColor(R.color.pf_bg))
}
// FamilyFragment.onViewCreated
ViewCompat.setTransitionName(b.hero, "family_${label}")
```

**Pitfalls**
- Remove `enterAnim` and the other anims from `toFamily`.
- Transition names must be unique per row and set in `bind()`.
- Without postponing Matches, the return transition cannot find the row: the RecyclerView has not laid it out yet.
- Navigation already uses `setReorderingAllowed(true)`.
- The hero draws under the status bar (W2/`fullBleed`). Insets must be applied before the transition captures
  bounds. Call `requestApplyInsets` in `onViewCreated`, as now.
- The Matches trunk reveal must not replay on return. The `animated` flag already prevents that.
- Not seekable for predictive back (see b). Back still works, but the transform plays after the gesture commits.
  If you want the back gesture to scrub, use `MaterialSharedAxis(Z)` for this route instead.
- Saved to Family uses a `LinearLayout` list, which is simpler (no postpone needed).

### d. Physics: SpringAnimation and FlingAnimation

**API.** `androidx.dynamicanimation:dynamicanimation` (`SpringAnimation`, `SpringForce`, `FlingAnimation`,
`FloatValueHolder`).

**Versions**
- Today: 1.0.0, through Material 1.12.
- **1.1.0** (stable 9 Apr 2025; it comes with Material 1.13+, or declare it directly). Maintenance mode.
- `dynamicanimation-ktx` was 1.0.0-beta01 (Mar 2025).

**Reduced motion**
- In the 1.1.0 source, `AnimationHandler` reads `ValueAnimator.getDurationScale()` and registers a duration-scale
  listener **on API 33+ only**. With scale 0, `deltaT` becomes `Integer.MAX_VALUE` and the spring settles at once.
- **Below API 33, and always in 1.0.0, springs ignore "Remove animations"**, so gate them with `motionEnabled()`.

**Why springs here.** They are interruptible and keep velocity: `animateToFinalPosition()` retargets mid-flight, and
`setStartVelocity()` writes the current velocity, so it injects an impulse into a running spring. That fixes W3 (one
spring per property instead of a StateListAnimator plus a ViewPropertyAnimator) and gives the years stepper
continuity on rapid taps.

**Recommended values** (Material 3 tokens):

| Use | Damping | Stiffness | Notes |
|---|---|---|---|
| Press squeeze (to 0.96 and back) | 0.9 | 1400 | Standard fast spatial |
| Chip or save "pop" | 0.6 | 800 | Expressive fast spatial; slight overshoot |
| Row or card movement | 0.9 | 700 | Standard default spatial |
| Alpha or colour | 1.0 | 1600 to 3800 | Effects springs; no bounce |
| Years ticker | 0.8 | 380 | Expressive default spatial |

Library constants for comparison: `STIFFNESS_HIGH` 10000, `MEDIUM` 1500, `LOW` 200, `VERY_LOW` 50;
`DAMPING_RATIO_MEDIUM_BOUNCY` 0.5, `LOW_BOUNCY` 0.75, `NO_BOUNCY` 1.0.

**Minimum API and fallback.** API 14+. On API 24 to 32, `if (!motionEnabled()) { set final value; return }`.

**Snippet**
```kotlin
/** One pair of springs per view for press + pop. Replaces press_scale on that view and View.pop(). */
class ScaleSpring(view: View) {
    private fun mk(p: DynamicAnimation.ViewProperty) = SpringAnimation(view, p, 1f).apply {
        spring.stiffness = 1400f; spring.dampingRatio = 0.9f
        setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE)
    }
    private val x = mk(DynamicAnimation.SCALE_X)
    private val y = mk(DynamicAnimation.SCALE_Y)
    fun press(down: Boolean) = listOf(x, y).forEach {
        it.spring.dampingRatio = 0.9f; it.animateToFinalPosition(if (down) 0.96f else 1f)
    }
    fun pop() = listOf(x, y).forEach {                       // bouncy release after a toggle
        it.spring.dampingRatio = 0.6f; it.setStartVelocity(2.5f); it.animateToFinalPosition(1f)
    }
}

@SuppressLint("ClickableViewAccessibility")
fun View.springPress(): ScaleSpring? {
    if (!context.motionEnabled()) return null
    stateListAnimator = null                                 // never two animators on scaleX/Y
    val s = ScaleSpring(this)
    setOnTouchListener { _, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> s.press(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> s.press(false)
        }
        false                                                // click, ripple and a11y unchanged
    }
    return s
}
```

**Pitfalls**
- Springs must be started and changed on the main thread.
- Cancel them in `onDestroyView`, or keep them on the view and let them die with it.
- `SpringAnimation(FloatValueHolder())` plus an update listener is the pattern for non-View values: Canvas progress,
  or a number.
- Use `FlingAnimation` only if you add a draggable surface. The tray and scroll views already fling.
- Keyboard accessibility clicks do not produce touch events, so add a `pop()` on toggle as well.

### e. Haptics

**API.** `ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.X)`, available since
**core 1.11.0-beta01**. The project's core-ktx 1.13.1 already has it, so no upgrade is needed.

**Constants and their fallbacks** (from `HapticFeedbackConstantsCompat.getFeedbackConstantOrFallback`):

| Constant | Native API | Fallback below it |
|---|---|---|
| `CONFIRM`, `REJECT`, `GESTURE_START`, `GESTURE_END` | 30 | CONFIRM to VIRTUAL_KEY, REJECT to LONG_PRESS, GESTURE_START to VIRTUAL_KEY, GESTURE_END to CONTEXT_CLICK |
| `TOGGLE_ON`, `TOGGLE_OFF` | 34 | CONTEXT_CLICK, CLOCK_TICK |
| `SEGMENT_TICK`, `SEGMENT_FREQUENT_TICK` | 34 | CONTEXT_CLICK, CLOCK_TICK |
| `GESTURE_THRESHOLD_ACTIVATE` / `DEACTIVATE` | 34 | CONTEXT_CLICK, CLOCK_TICK |
| `DRAG_START` | 34 | LONG_PRESS |
| `KEYBOARD_RELEASE`, `VIRTUAL_KEY_RELEASE`, `TEXT_HANDLE_MOVE` | 27 | NO_HAPTICS |
| `CLOCK_TICK`, `CONTEXT_CLICK` (23), `VIRTUAL_KEY`, `LONG_PRESS`, `KEYBOARD_TAP` | 21 to 23 | - |

`NO_HAPTICS` (-1) is a no-op. `FLAG_IGNORE_VIEW_SETTING` exists. The platform's `FLAG_IGNORE_GLOBAL_SETTING` is
ignored for normal apps from API 33.

**Mapping for PathFinder**

| Interaction | Haptic |
|---|---|
| Chip check / uncheck | `TOGGLE_ON` / `TOGGLE_OFF` |
| Segment tabs, education radio, row expand | `SEGMENT_TICK` |
| Years +/- and presets | `SEGMENT_FREQUENT_TICK` |
| Save | `CONFIRM` |
| Unsave, remove pick | `TOGGLE_OFF` |
| "Yes, it fits", reason chosen | `CONFIRM` |
| "Not really" | `SEGMENT_TICK` (not REJECT: the user did nothing wrong) |

**Respecting the user's setting.** Always go through `View.performHapticFeedback` or `ViewCompat`. They honour the
system "Touch feedback" setting and `android:hapticFeedbackEnabled`, and need no VIBRATE permission. Do not use
`Vibrator` for UI feedback. Haptics are not motion: keep them when animations are off. Fire them only for
user-initiated actions, never on programmatic state changes.

**Snippet**
```kotlin
fun View.hapticToggle(on: Boolean) = ViewCompat.performHapticFeedback(
    this, if (on) HapticFeedbackConstantsCompat.TOGGLE_ON else HapticFeedbackConstantsCompat.TOGGLE_OFF)
fun View.hapticSegment() = ViewCompat.performHapticFeedback(this, HapticFeedbackConstantsCompat.SEGMENT_TICK)
fun View.hapticConfirm() = ViewCompat.performHapticFeedback(this, HapticFeedbackConstantsCompat.CONFIRM)
```

**Pitfalls**
- Below API 30, `REJECT` falls back to `LONG_PRESS`, a heavy buzz. Avoid REJECT, or pass `NO_HAPTICS` on older
  devices.
- The emulator has no vibration, so test on a real phone.
- The async "matching done" haptic should not repeat after rotation.

### f. Reveal and list motion

**RecyclerView**
- `androidx.recyclerview:recyclerview:1.4.0` (15 Jan 2025; requires compileSdk 35, which the project has).
  It adds `setFrameContentVelocity` for adaptive refresh rate during flings.
- `DefaultItemAnimator` is fine for insert, remove and move. A custom `ItemAnimator` is only worth it for
  payload-driven change animations, and it is more code than this project needs.
- **`LayoutAnimationController` / `android:layoutAnimation`** uses the old `Animation` class: it does not honour
  reduced motion, and it replays on `scheduleLayoutAnimation`. Keep the hand-made reveal instead.

**Expand/collapse (fixes W7).** One `TransitionManager.beginDelayedTransition(recyclerView, ChangeBounds + Fade)`
before the payload notify animates the row growing and the rows below moving together. It is cheap for 8 rows.
ChangeBounds suppresses RecyclerView layout while it runs.
```kotlin
// MatchesFragment
b.list.itemAnimator = null           // list only changes via submit(); avoid two systems animating the same rows
private val expand = TransitionSet().apply {
    addTransition(ChangeBounds()); addTransition(Fade(Fade.IN).addTarget(R.id.details))
    duration = 280; interpolator = EaseOut
}
// pass to the adapter as a callback; call just before notifyItemChanged(pos, PAYLOAD_TOGGLE)
val beforeToggle = { if (requireContext().motionEnabled()) TransitionManager.beginDelayedTransition(b.list, expand) }
```
Pitfalls:
- If the expanded row ends partly off-screen, rows that appear newly have no start state. Call
  `smoothScrollToPosition` in a `TransitionListener.onTransitionEnd`.
- Do not animate `details` height with a per-frame `requestLayout`: it re-lays out the whole list every frame.
- A second tap mid-flight starts a new transition from the current bounds, which is acceptable.

**Matches trunk (fixes W4).** Keep the `scaleY` trunk; it is the cheapest possible approach. Fire each stop's pop
from the trunk's update listener, when `y` crosses that stop's centre, instead of using fixed delays:
```kotlin
val stopY = stops.map { s -> (s.parent as View).let { it.top + (it.parent as View).top } + s.top + s.height / 2f }
val fired = BooleanArray(stops.size)
addUpdateListener { a ->
    val y = spanTop + (a.animatedValue as Float) * (spanBottom - spanTop)
    /* ...trunk scaleY as now... */
    stopY.forEachIndexed { i, sy -> if (!fired[i] && y >= sy) { fired[i] = true; popStop(stops[i]); popRow(rows[i]) } }
}
```
Compute `stopY` relative to the list, the same way `trunks` is computed today.

**Stroke draw: AVD versus Canvas**

| | AVD `trimPathEnd` (Welcome today) | Custom View + `PathMeasure` |
|---|---|---|
| Thread | RenderThread on API 25+ | UI thread |
| Cost | No code | ~60 lines |
| Behaviour | Smooth under UI load, but cannot be synced with UI-thread motion, seeked or reversed | Exactly synced with stops, labels and springs; seekable; works with data-driven paths |
| Best for | Static decorative shapes | Data-driven or seekable paths |

Recommendation:
- Keep the AVD for Welcome. Start the label and step choreography from the AVD's `registerAnimationCallback`
  (`onAnimationEnd`), or accept the small drift.
- Use Canvas only if you want a data-driven route (for example the Saved timeline) or predictive-back scrubbing.

```kotlin
class RouteLineView(c: Context, a: AttributeSet?) : View(c, a) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 4f.dpF
        color = c.getColor(R.color.pf_accent)
    }
    private val full = Path(); private val part = Path(); private val pm = PathMeasure()
    var progress = 0f; set(v) { field = v; invalidate() }          // drive with ValueAnimator or a spring
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        full.rewind(); full.moveTo(w * .06f, h * .9f); full.cubicTo(w * .4f, h * .9f, w * .5f, h * .15f, w * .92f, h * .14f)
        pm.setPath(full, false)
    }
    override fun onDraw(cv: Canvas) {
        part.rewind()                                               // no allocation in onDraw
        pm.getSegment(0f, pm.length * progress, part, true)
        cv.drawPath(part, line)
        // stops: pm.getPosTan(distance, pos, null) once in onSizeChanged; draw circles scaled by per-stop springs
    }
}
```
Pitfalls:
- A changing path is re-tessellated every frame, so keep paths short and simple.
- Precompute stop positions with `getPosTan`.
- Set `contentDescription` and `importantForAccessibility` on the container, as the hero does now.

**Skills chips (W9).** Inflate each chip once per screen, then filter by `isVisible`. Wrap filter changes in
`TransitionManager.beginDelayedTransition(b.chips, ChangeBounds + Fade)`, gated by `motionEnabled()`.

### g. Number tickers and text

**API.** `ValueAnimator.ofInt` (or a spring on `FloatValueHolder`) plus `TextView.setText`. Use `fontFeatureSettings="tnum"`
only on fonts that have it. **Space Grotesk does; the bundled DM Sans files do not (W11).** Put numbers in Space
Grotesk, or ship a DM Sans build that has `tnum`.

**Snippet**
```kotlin
fun TextView.countTo(target: Int, ms: Long = 700) {
    contentDescription = "$target percent"                     // TalkBack reads only the final value
    if (!context.motionEnabled()) { text = "$target%"; return }
    (getTag(R.id.ticker) as? Animator)?.cancel()
    ValueAnimator.ofInt(0, target).apply {
        duration = ms; interpolator = EaseOut
        addUpdateListener { text = "${it.animatedValue}%" }
        doOnEnd { setTag(R.id.ticker, null) }
        setTag(R.id.ticker, this); start()
    }
}
```

**Pitfalls**
- Give the TextView a fixed width (measure "100%" once and set `minWidth`). Otherwise `wrap_content` causes a
  `requestLayout` on every frame where the digit count changes, and the layout shifts.
- Do not combine **autosizing** (`TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration`) with a ticker. It
  re-measures on every `setText`, and the size can jump between frames.
- Never put a live region on a ticking view. It would announce every frame.
- `announceForAccessibility` is deprecated in API 36. Use `ViewCompat.setStateDescription` or a polite live region
  on a separate summary view.
- Years stepper: an odometer of two stacked TextViews, out and in, both on springs. Velocity carries over between
  rapid taps, unlike today's `cancel()` and restart.

### h. Reduced motion (correct check on minSdk 24)

**What "Remove animations" does.** The Accessibility toggle sets the global window, transition and animator scales
to 0. No `AccessibilityManager` API exposes it.

**Which APIs to use**
- API 26+: `ValueAnimator.areAnimatorsEnabled()`. Its javadoc says it is also false when Battery Saver disables
  animations.
- API 33+: `ValueAnimator.getDurationScale()` and `registerDurationScaleChangeListener()` for live changes.
- API 24 to 25: read `Settings.Global.ANIMATOR_DURATION_SCALE`, as today.

**What honours the scale automatically**
- Honours it: everything built on `Animator`. That includes `ViewPropertyAnimator`, StateListAnimator,
  AndroidX/Material Transitions, `DefaultItemAnimator`, ProgressIndicator, and (for this setting) the AVD.
- Ignores it: `R.anim` tweens (W1) and DynamicAnimation springs below API 33.

**Snippet**
```kotlin
fun Context.motionEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
    else Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
```

**Fallback rule.** With motion off, the end state is applied instantly and haptics still fire. Do not skip state
changes. Re-check the flag when a screen starts, not once per process.

### i. Splash screen to Welcome handoff

**Coordinates.** `androidx.core:core-splashscreen:1.2.0` is the latest stable. 1.0.1 is the long-known-good
fallback. 1.2.0's POM depends only on appcompat-resources 1.7.0 and kotlin-stdlib 2.0.21, but do a build check on
compileSdk 35 before relying on it.

**API**
- Call `installSplashScreen()` before `super.onCreate`.
- Compat theme `Theme.SplashScreen` with `windowSplashScreenBackground`, `windowSplashScreenAnimatedIcon`,
  `windowSplashScreenAnimationDuration`, `windowSplashScreenIconBackgroundColor` and `postSplashScreenTheme`.
- `setKeepOnScreenCondition { }` and `setOnExitAnimationListener { provider -> ... provider.remove() }`.
- `SplashScreenViewProvider` exposes `view`, `iconView`, `iconAnimationStartMillis` and
  `iconAnimationDurationMillis`.

**Minimum API and fallback**
- The compat library shows the splash on API 23+.
- **On API < 31 the icon cannot be animated** (library KDoc); it is drawn statically.
- An animated icon (AVD, about 1000 ms or less) only animates on API 31+.

**Snippet** (fixes W6 and hands off to the route draw)
```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    val splash = installSplashScreen()
    super.onCreate(savedInstanceState)
    // Hold the first frame until we know Welcome vs Matches, so returning users never see Welcome.
    splash.setKeepOnScreenCondition { vm.hasEarlierRun.value == null }
    splash.setOnExitAnimationListener { p ->
        p.iconView.animate().alpha(0f).scaleX(.85f).scaleY(.85f).setDuration(160).start()
        p.view.animate().alpha(0f).setDuration(220).withEndAction { p.remove() }.start()
        vm.splashDone.value = true          // WelcomeFragment starts its reveal on this signal
    }
    // ...
}
```

**Pitfalls**
- `WelcomeFragment` must not start its reveal in `onViewCreated` unconditionally. Start it on `splashDone`, with a
  timeout fallback of about 300 ms. The exit callback may not run if the splash was not shown, for example on some
  launches from Android Studio or adb on Android 12, or on configuration recreation.
- Move the existing `values-v31` platform attributes into the compat starting theme. The attribute names have no
  `android:` prefix there.
- Keep the condition lambda fast; it runs before every draw.

### j. Lottie

**Coordinates.** `com.airbnb.android:lottie:6.7.1` is the latest on Maven Central; there has been no release since
2024/25. Apache-2.0 licence. Pure Java/Kotlin with no native code; measure its size with APK Analyzer rather than
assuming a number.

**Behaviour**
- It honours a system animator scale of 0 (jumps to the end) unless `setIgnoreDisabledSystemAnimations(true)` is set.
- It renders on the UI thread through Canvas.
- `.lottie` (dotLottie zip) parsing has been supported since 3.5.0.
- LottieFiles' separate `dotlottie-android` uses a native renderer, is larger, and is not needed here.

**When it beats AVD or Canvas.** Designer-made After Effects motion with many layers, masks and easing curves; or
when you need the same asset on iOS and web.

**Verdict for PathFinder: do not add it.** The route motif is a few strokes and circles. AVD (static shapes) and the
Canvas view (data-driven) cover it, keep the token colours and dark mode, and add no dependency.

### k. Edge-to-edge (targetSdk 35+) and IME animation

**Background**
- Targeting 35 on Android 15 enforces edge-to-edge. `android:statusBarColor` and `navigationBarColor` are deprecated
  and ignored there; the theme sets them anyway, which is harmless.
- `enableEdgeToEdge()` from activity 1.8+ (already present) replaces `setDecorFitsSystemWindows(false)` plus manual
  bar colours, and adds a nav-bar contrast scrim on 3-button nav.
- core 1.16.0 adds `ViewGroupCompat.installCompatInsetsDispatch(root)` to fix sibling insets dispatch below API 30.
  It arrives with Material 1.14, or by bumping core-ktx to 1.16.0.

**IME API.** `ViewCompat.setWindowInsetsAnimationCallback(view, WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP))`
with `onPrepare`, `onStart`, `onProgress` and `onEnd`.
- API 30+: real per-frame IME insets.
- API 21 to 29: the compat library emulates the animation (IME 160 ms, system bars 250 ms) when `adjustResize` is
  set, which the manifest already does.

**Snippet** (footer rides the keyboard instead of vanishing; fixes W8)
```kotlin
ViewCompat.setWindowInsetsAnimationCallback(b.footer, object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
    var from = 0f; var to = 0f
    override fun onPrepare(a: WindowInsetsAnimationCompat) { from = b.footer.bottom.toFloat() }
    override fun onStart(a: WindowInsetsAnimationCompat, bounds: WindowInsetsAnimationCompat.BoundsCompat)
        : WindowInsetsAnimationCompat.BoundsCompat {
        to = b.footer.bottom.toFloat()
        b.footer.translationY = from - to                      // hold the old position on the first frame
        return bounds
    }
    override fun onProgress(insets: WindowInsetsCompat, running: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
        val ime = running.firstOrNull { it.typeMask and WindowInsetsCompat.Type.ime() != 0 } ?: return insets
        b.footer.translationY = (from - to) * (1 - ime.interpolatedFraction)
        return insets
    }
    override fun onEnd(a: WindowInsetsAnimationCompat) { b.footer.translationY = 0f }
})
```
This relies on the root's IME padding (`MainActivity.applyInsets`) still producing the end layout. If you keep the
"tuck the footer away while typing" design, fade and translate it out in `onProgress` instead, and set INVISIBLE (not
GONE) in `onEnd` so the chip list does not jump.

**Pitfalls**
- Handle the IME in one place. The activity root listener and a fragment listener both reacting to IME insets will
  double-apply them.
- With motion off, the callback still runs (driven by the IME). That is fine: it follows the user's own keyboard.
- Newer platforms (API 37.2+) also offer `ViewTreeObserver.WindowInsetsAnimationListener`. That is irrelevant for
  minSdk 24.

### l. Performance verification (60/120 fps)

**Fastest checks, no new code.** Use a release-like build, on a real low-end phone.
- Add `buildTypes { create("benchmark") { initWith(getByName("release")); signingConfig = signingConfigs.getByName("debug"); isDebuggable = false } }`.
  Debuggable builds stutter on their own.
- Run `adb shell dumpsys gfxinfo ke.ac.strathmore.pathfinder reset`, perform the interaction, then
  `adb shell dumpsys gfxinfo ke.ac.strathmore.pathfinder`. Read janky frames and the p50/p90/p95/p99 frame times.
  Append `framestats` for per-frame timestamps of the last 120 frames.
- Developer options > "Profile HWUI rendering" (on-screen bars) and "Debug GPU overdraw".
- Perfetto: Android Studio Profiler > "Capture System Activities", or record at ui.perfetto.dev. Look at the
  FrameTimeline "Expected vs Actual" tracks (API 31+), then at main thread versus RenderThread.

**In-app.** `androidx.metrics:metrics-performance:1.0.0` (JankStats, stable 8 Oct 2025):
```kotlin
jank = JankStats.createAndTrack(window) { f -> if (f.isJank) Log.w("Jank", f.toString()) }
PerformanceMetricsState.getHolderForHierarchy(binding.root).state?.putState("screen", "Matches")
```
Debug builds only; remove it before the evaluation build.

**Optional.**
- Macrobenchmark `FrameTimingMetric` (`frameOverrunMs`, `frameDurationCpuMs`) and `StartupTimingMetric`.
  Coordinates: `androidx.benchmark:benchmark-macro-junit4` 1.5.0 (9 Sep 2026; 1.4.1 is the conservative choice) in a
  separate `com.android.test` module, plus uiautomator.
- Baseline Profiles: `androidx.profileinstaller:profileinstaller:1.4.1` plus the `androidx.baselineprofile` plugin
  (same version line as benchmark).
  - They only apply to **release** builds.
  - Generating them below API 33 needs a rooted device or an AOSP emulator image.
  - The app is small and its cold start is already fast. **Skip both for this deadline.**

---

## 3. Dependency upgrade table

| Artifact | Current | Recommended now (stays on compileSdk 35 / AGP 8.7.3 / Kotlin 2.0.21) | Latest (Oct 2026) and what it needs | What it unlocks | Risk |
|---|---|---|---|---|---|
| `com.google.android.material:material` | 1.12.0 | **1.13.0** | 1.14.0 (compileSdk 35 OK; minSdk 23; core 1.16.0) | 1.13: `motionSpring*`, `MotionUtils.resolveThemeSpringForce`, LoadingIndicator, wave progress attributes, ButtonGroup/SplitButton, dynamicanimation 1.1.0. 1.14: Expressive themes and styles (Wavy styles, expressive springs and buttons) | 1.13 low (built on this exact toolchain). 1.14 medium (visual changes if the theme is switched) |
| `androidx.core:core-ktx` | 1.13.1 | 1.13.1, or 1.16.0 together with Material 1.14 | 1.19.1 (1.17+ ships API 36 APIs and needs compileSdk 36; 1.18+ needs 36.1 and AGP 8.13) | 1.16: `installCompatInsetsDispatch`. HapticFeedbackConstantsCompat and WindowInsetsAnimationCompat are already there | Low up to 1.16; high above it |
| `androidx.fragment:fragment-ktx` | 1.8.5 | **1.8.9** | 1.9.1 (lifecycle 2.10 and minSdk 23; probably compileSdk 36; verify) | Predictive-back fixes in 1.8.6 to 1.8.9 (crash on fast back, cancelled-gesture animator bug, state after interrupted gesture) | Low (patch) |
| `androidx.navigation:navigation-*-ktx` | 2.8.4 | **2.8.9** | 2.9.8 (Kotlin 2.0 language level, which is OK); 2.10.2 (minSdk 24, KMP; check compileSdk) | Bug fixes. Nothing new for Views motion; `FragmentNavigatorExtras` is already in 2.8 | Low for 2.8.9; medium for 2.9+ |
| `androidx.activity` | 1.8.0 (transitive) | No change (1.10.1 if declared explicitly) | 1.13.0 (1.11.0+ is compiled against API 36) | `enableEdgeToEdge`, `BackEventCompat` (both already in 1.8) | Low |
| `androidx.transition:transition` | 1.5.0 (transitive) | No change (1.5.1 patch optional) | 1.6.0 (minSdk 23) | Seeking for predictive back (already in 1.5.0) | Low |
| `androidx.dynamicanimation:dynamicanimation` | 1.0.0 (transitive) | **1.1.0** (comes with Material 1.13) | 1.1.0 | Springs honour "Remove animations" on API 33+ | Low |
| `androidx.recyclerview:recyclerview` | 1.3.2 | 1.4.0 | 1.4.0 (requires compileSdk 35, OK) | Adaptive refresh during flings, better traces | Low |
| `androidx.core:core-splashscreen` | none | 1.2.0 (1.0.1 fallback) | 1.2.0 | Splash on API 23 to 30, keep-on-screen condition (fixes the Welcome flash), exit handoff | Low to medium (theme wiring) |
| `androidx.metrics:metrics-performance` | none | 1.0.0 (debug only) | 1.0.0 | JankStats frame logging | Low |
| `androidx.benchmark:benchmark-macro-junit4` + `androidx.baselineprofile` + `androidx.profileinstaller` | none | Skip | 1.5.0 / 1.5.0 / 1.4.1 | FrameTimingMetric, startup profiles | Medium to high (new module, rooted device or AOSP image below 33) |
| `com.airbnb.android:lottie` | none | Skip | 6.7.1 | After Effects assets | Not needed |
| AGP / Gradle / Kotlin / compileSdk | 8.7.3 / 8.9 / 2.0.21 / 35 | Keep | AGP 9.4.0 (Gradle 9.6). compileSdk 36 needs AGP 8.9+ and Gradle 8.11.1; 36.1 needs AGP 8.13; 37 needs AGP 9.x | Access to the newest AndroidX | **High before mid-November**: a Kotlin bump forces a KSP bump (Room), and AGP 9 changes the build DSL |

Notes:
- Gradle can silently resolve a newer transitive version than you declare. After any bump, run
  `gradlew :app:dependencies --configuration debugRuntimeClasspath` and confirm nothing pulls core 1.17+ or
  activity 1.11+. Those would fail the build with "requires compileSdk 36".
- The project has `nonTransitiveRClass=true`, so reference `com.google.android.material.R.attr.*` and
  `R.style.Motion_Material3_*` explicitly.

---

## 4. Risks for a student team (deadline mid-November, evaluation before 16 Nov)

**Safe (do now, about 1 to 2 days, low regression risk)**
1. Haptics: switch to `ViewCompat.performHapticFeedback` with semantic constants. No dependency change.
2. `motionEnabled()`: use `areAnimatorsEnabled()` on API 26+.
3. Replace `pop()` and `press_scale` on chips with one spring per view (W3). Gate with `motionEnabled()`.
4. Tie Matches stop pops to the trunk position (W4).
5. Patch bumps: fragment 1.8.9, navigation 2.8.9, Material 1.13.0 (same toolchain). Build and test once.
6. Number ticker on the top-match % with a fixed width and a final-value content description. Fix the DM Sans `tnum`
   no-op (W11).

**Moderate (worth it, 2 to 4 days, needs a careful walk-through of every screen)**
7. Replace `R.anim` nav transitions with MaterialSharedAxis (X) for onboarding and MaterialFadeThrough for tabs.
   Add `enableOnBackInvokedCallback`. This needs W2 fixed first: move the top inset and bottom-nav show/hide into
   the fragments, or overlay the nav bar. Test on API 34/35 (predictive back), API 24 and API 29, with "Remove
   animations" on and off.
8. Expand/collapse with `beginDelayedTransition(ChangeBounds + Fade)` and `itemAnimator = null`.
9. Keyboard-synchronised footer with `WindowInsetsAnimationCompat` (W8).
10. `core-splashscreen` with a keep-on-screen condition (W6) and a reveal started on exit, plus a timeout fallback.

**Risky (defer until after the evaluation)**
11. Container transform from a RecyclerView row to the Family hero. Postpone/return edge cases interact with the
    edge-to-edge hero, and it is not seekable for predictive back.
12. Switching to `Theme.Material3Expressive.*` or Material 1.14.0 Expressive styles (visual regressions across all
    screens).
13. compileSdk 36+, AGP 8.9+ or 9.x, Kotlin 2.1+, or any AndroidX that needs them: a toolchain cascade, and the
    Room/KSP version must move with Kotlin.
14. Macrobenchmark and Baseline Profiles (new module, device constraints), Lottie (not needed), and a Canvas route
    view for Welcome (the AVD already works).

**Process risks**
- Every motion change needs a check with "Remove animations" on. `R.anim` and springs below API 33 are the two
  places it silently fails.
- Emulator fps tells you nothing. Measure on the slowest Android phone the team can borrow (an API 24 to 29 device
  is ideal for the compat paths), with a non-debuggable build.
- Keep the evaluation build frozen about a week before Phase 2. Motion polish must not break the Room feedback
  export or the Matching flow.
- The team must understand and own the code (ICS 3202 conduct clause). Prefer the smaller, explainable patterns
  above (one spring helper, one transition helper) over clever abstractions.

---

## Sources

- MDC-Android releases 1.13.0 / 1.14.0: https://github.com/material-components/material-components-android/releases (and `/tag/1.13.0`, `/tag/1.14.0`)
- Material Maven metadata and POMs: https://dl.google.com/android/maven2/com/google/android/material/material/maven-metadata.xml
- MDC docs: `docs/getting-started.md`, `docs/theming/Motion.md` (1.13.0 and master), `docs/components/LoadingIndicator.md`, `ProgressIndicator.md`, `ButtonGroup.md`, `CommonButton.md`; source `motion/res/values/tokens.xml`, `styles.xml`, `MotionUtils.java`, `transition/MaterialVisibility.java`, `MaterialContainerTransform.java`
- Fragment releases and the support table: https://developer.android.com/jetpack/androidx/releases/fragment ; https://developer.android.com/guide/fragments/animate
- Predictive back: https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture ; https://developer.android.com/guide/navigation/custom-back/support-animations-views ; https://developer.android.com/codelabs/predictive-back ; https://developer.android.com/about/versions/16/behavior-changes-16
- Navigation releases: https://developer.android.com/jetpack/androidx/releases/navigation ; `FragmentNavigator.kt` (androidx-main)
- Activity, core, lifecycle, transition, dynamicanimation, recyclerview, metrics, benchmark, profileinstaller release pages under https://developer.android.com/jetpack/androidx/releases/
- `HapticFeedbackConstantsCompat.java`, `WindowInsetsAnimationCompat.java`, `DynamicAnimation.java`, `AnimationHandler.java`, `SpringAnimation.java`, `SplashScreen.kt`, `FragmentAnim.java` (androidx-main on GitHub)
- AOSP `ValueAnimator.java`, `Animation.java` (aosp-mirror)
- AnimatedVectorDrawable reference (RenderThread on API 25+): https://developer.android.com/reference/android/graphics/drawable/AnimatedVectorDrawable
- Keyboard insets animation: https://developer.android.com/develop/ui/views/layout/sw-keyboard
- Splash screen: https://developer.android.com/develop/ui/views/launch/splash-screen
- Baseline Profiles: https://developer.android.com/topic/performance/baselineprofiles/create-baselineprofile
- AGP compatibility: https://developer.android.com/build/releases/about-agp
- Lottie: https://github.com/airbnb/lottie-android (README, CHANGELOG), https://repo1.maven.org/maven2/com/airbnb/android/lottie/maven-metadata.xml
- Font feature check: local fontTools 4.66.1 on `app/src/main/res/font/*.ttf`
