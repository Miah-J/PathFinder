# Quality: performance baselines

Numbers from a real phone, never an emulator. CI only checks that the benchmarks compile.

## Baseline, 22 Dec 2026
Galaxy SM-A566B, Android 17, 8 cores, 120 Hz (8.3 ms a frame). Play flavour, `benchmark` build type: release settings
with R8, debug signed, app id
`ke.ac.strathmore.pathfinder.play.bench` (`io.github.miah_j.pathfinder.bench` since 1.0.0). Dark mode, animations on.

### Start and frames (`:benchmark`)
Medians of 10 iterations. "Before" has only the libraries' profiles; "after" adds the app's own
(`app/src/play/baselineProfiles/baseline-prof.txt`). "Compiled" is `CompilationMode.Partial`, what a store install gets;
"not compiled" is `None`, a control the profile cannot change.

| Time to first frame, ms (median / p90) | Before, not compiled | Before, compiled | After, not compiled | After, compiled | Budget |
|---|---|---|---|---|---|
| Cold start | 452 / 518 | 408 / 438 | 422 / 453 | **400 / 409** | 1,000 |
| Warm start | 99 / 103 | 98 / 113 | 104 / 135 | 96 / 116 | |
| Hot start (3 to 8 usable iterations) | 64 / 70 | 56 / 59 | 57 / 64 | 64 / 78 | |

| Frame CPU time, ms, compiled (p50 / p95 / p99) | Before | After | p95 budget |
|---|---|---|---|
| Picking six skills | 5.7 / 10.8 / 16.4 | 5.5 / 9.5 / 15.1 | 16 |
| Matches reveal | 7.4 / 14.2 / 31.3 | 7.0 / 11.5 / 29.7 | 16 |
| Scrolling Matches | 4.4 / 7.0 / 12.9 | 4.6 / 7.5 / 16.5 | 16 |
| Career family pager swipe | 4.9 / 8.2 / 34.7 | 4.8 / 7.7 / 33.3 | 16 |

Reading it:
- Compiling helps cold start by 22 to 44 ms. The app's own rules add no gain these runs can show: 408 to 400 ms, while
  the control moved 30 ms between the same two runs. The profile ships because it costs about 2.5 KB.
- `frameOverrunMs` is above zero for 44% (skills), 81% (reveal), 34% (scroll) and 23% (pager) of frames after. In the
  one trace read per flow (not scroll), most late frames are "buffer stuffing": frames queued one behind a late one,
  evenly paced. The skills trace also has 57 of 335 frames marked "Dropped Frame", not explained yet.
- Two slow frames were real main-thread work, and both are fixed below. **Matches reveal:** one frame of about 85 ms as results arrive; the list
  lays out every row at once (37 ms inflating views, 30 ms of it creating rows, and 19 ms binding). **Pager:** the first
  drag takes 39 ms, 26 ms of it inflating the next page.

**After fixing the two slow frames** (same day, compiled, 10 iterations, CPU time in ms):

| Flow | p95 / p99 | Slowest frame in each run | Late frames |
|---|---|---|---|
| Matches reveal, before the fix | 11.5 / 29.7 | 90 to 101 | 81% |
| Matches reveal, after | 11.9 / 22.0 | **44 to 57** | 78% |
| Pager swipe, before the fix | 7.7 / 33.3 | 35 to 58 | 23% |
| Pager swipe, after | 6.4 / 10.9 | **11 to 17** | 4.7% |

Matches builds its rows between frames while the results wait for the screen to arrive, and a closed row makes its
skill chips when it first opens. The pager builds the further pages once the screen has been still for a moment, so all
six stay in memory. The reveal's slowest frame still misses 16 ms: it fills in and measures every row at once. A swipe in
the first second or so after the pager opens can still build a page as it did before.

Same phone, before those fixes, `dumpsys gfxinfo`, one pass per flow without tracing, next to 4 Nov (0.4.0 study build, so the screens
differ as well):

| Flow | 4 Nov: janky, p99 | 22 Dec: janky, p99 | Goal |
|---|---|---|---|
| Picking skills | 4.5%, 18 ms | 2.9%, 17 ms (279 frames) | under 1% janky |
| Matches reveal | 0.9%, 17 ms | 2.0%, 85 ms (199 frames) | |
| Scrolling Matches | 1.3%, not recorded | 0.8%, 8 ms (132 frames) | |

### On-device engine (`:microbenchmark`)
50 measurements each, code compiled ahead of time, six skills and two years of coding. Loads read a file already in
the page cache; a first load from storage was not measured.

| Benchmark | Median, ms | p90, ms | Allocations | Budget, ms |
|---|---|---|---|---|
| Load `model.pfm` | 4.72 | 4.81 | 568 | 50 |
| Load `model_wants.pfm` | 4.82 | 4.90 | 1,080 | 50 |
| Whole engine, no wants (model, facts, calibration) | 11.29 | 11.48 | 53,109 | 50 |
| Whole engine, wants | 11.87 | 12.20 | 54,381 | 50 |
| Encode a profile | 0.002 | 0.002 | 38 | |
| Scores, six families | 0.019 | 0.020 | 62 | |
| Match, six families with reasons | 0.714 | 0.732 | 770 | 1 |
| Match with wants | 0.779 | 0.799 | 970 | 1 |
| Effects | 0.118 | 0.119 | 109 | |
| Gains, every skill | 1.082 | 1.112 | 1,446 | 20 |
| Plan, five steps | 4.79 | 4.86 | 3,815 | 100 |
| Skills live re-score per pick | 0.172 | 0.218 | 77 | 8 |

Sizes in the APK, stored compressed: `model.pfm` 999,672 to 290,232 bytes, `model_wants.pfm` 1,008,020 to 291,209. The
pair is 581 KB, over the plan's 500 KB growth budget; either model alone is under it.

## What Compose adds, 24 Dec 2026
Journey is the one Compose screen. `bundlePlayRelease` before it (the build of 23 Dec) and with it, compressed sizes in KB:

| Part of the bundle | Before | With Journey | Added |
|---|---|---|---|
| Code (dex) | 1,215 | 1,922 | 707 |
| Resources and the rest | 913 | 933 | 19 |
| Native code, one phone's share | 0 | 4 | 4 |
| Models and catalog | 720 | 720 | 0 |
| **What a phone gets, about** | **2,848** | **3,579** | **731** |
| R8 mapping and metadata, which stay with Google | 2,032 | 3,536 | 1,504 |

The bundle file itself goes from 5.07 to 7.33 MB, under the 10 MB limit in `tools/check_play_bundle.py`. No permission was
added. The small native library is `libandroidx.graphics.path`, which Compose brings.

Compose starts with the first Compose screen, not with the app, and cold start held (next section).

## With Journey, 30 Dec 2026
The same phone and build type as on 22 Dec, on USB power, 100% charged, 33.5 C before and 35.5 C after, thermal
status 0 both times. 10 iterations each. The baseline profile was recorded again the same day and now covers Interests, the skill
search and Journey.

| Time to first frame, ms (median / slowest) | Not compiled | Compiled | Budget |
|---|---|---|---|
| Cold start | 494 / 593 | **406 / 486** | 1,000 |
| Warm start | 108 / 119 | 106 / 172 | |
| Hot start (8 and 2 usable iterations) | 53 / 61 | 62 / 67 | |

| Compiled | Frame CPU time, ms (p50 / p95 / p99) | Slowest frame in each run | Late frames | p95 budget |
|---|---|---|---|---|
| Picking six skills | 5.5 / 9.7 / 14.5 | 15 to 21 | 42% | 16 |
| Typing in the skill search | 4.1 / 11.2 / 16.1 | 14 to 31 | 18% | 16 |
| Matches reveal (the first match) | 6.8 / 10.2 / 21.9 | 45 to 53 | 81% | 16 |
| Scrolling Matches | 4.6 / 7.4 / 18.1 | 13 to 28 | 34% | 16 |
| Career family pager swipe | 4.7 / 6.4 / 9.7 | 12 to 18 | 7% | 16 |
| Journey's first opening | 5.0 / 7.9 / 16.5 | 19 to 23 | 47% | 16 |
| Journey's replay | 5.0 / 8.7 / 15.8 | 11 to 19 | 26% | 16 |
| Scrolling Journey | 4.9 / 9.7 / 13.6 | 12 to 27 | 57% | 16 |

- **Everything is within its budget.** Cold start is level with 22 Dec (400), before Journey and Compose were added.
- **Journey opens in 63 ms** (median; 52 to 70), from the tap to the end of the frame that builds the screen. That frame
  takes 21 ms, the slowest of the opening. It is the first opening since the app started, with two runs to draw; a longer
  history was not measured.
- Late frames have `frameOverrunMs` above zero, as on 22 Dec. Most are late by a few ms: only 0 to 3% are more than
  16.7 ms late.
- The reveal still has one frame of about 50 ms in every run, as after the fix on 22 Dec.
- The flows to Matches now pass through Interests, which the benchmarks did not do on 22 Dec, so compare the two days'
  figures with care.

## Flow tests on a phone in use
The flow tests keep their data in files of their own (`TestOverrides.filePrefix`), so they never open the app's database.
A killed run leaves the data alone, and the next run puts back the font size and animation settings it had changed.
`tools/interrupted_run_check.py` kills a run on GitHub's emulator on every pull request to check both.
**Never run `connected...AndroidTest` against a phone in use:** Gradle uninstalls the app when it finishes, and its data
goes with it. Install both APKs with `adb install -r` and start the tests with `am instrument`.

## Running them
1. Read `settings get global animator_duration_scale`. **Null does not prove animations are on:** if a test set 0 and
   then deleted the setting, the phone stays at 0. Put `1.0`, then delete, and check that Welcome draws about 150 frames
   (`dumpsys gfxinfo`); at 0 it draws 2 or 3.
2. Keep the phone unlocked and awake (about 40 minutes for `:benchmark`).
3. Build `:app:assemblePlayBenchmark :benchmark:assembleBenchmark`, install both, then
   `am instrument -w -e class <StartupBenchmark,FlowBenchmark, full names>
   ke.ac.strathmore.pathfinder.benchmark/androidx.test.runner.AndroidJUnitRunner`. Without the filter it also runs the
   profile generator.
   To time the flows compiled only, as on 30 Dec (35 minutes in all), add
   `-e tests_regex '.*(StartupBenchmark#.*|FlowBenchmark#.*\[(?!None).*)'`.
4. The engine: build `:microbenchmark:assembleReleaseAndroidTest`, install, run `cmd package compile -m speed -f` on it,
   then `am instrument` with `androidx.benchmark.junit4.AndroidBenchmarkRunner`.
5. Regenerate the profile after a screen changes (about 30 minutes): `benchmark/build.gradle.kts` has the steps.
