# Profile, Saved and the study build (execution plan, 4 Nov 2026)

Goal: bring Profile and Saved up to the standard of Matches and Career family, fix the two layout findings from the
phone check, then ship one tested participant build (0.5.0) by 7 Nov, so the Phase 2 evaluation can run from 8 Nov and
finish before 16 Nov.

Controller: the session "UI polish work in progress", id `local_1f3c988a-b7f2-4a47-97d6-9a6602ed2dc3`. It hands out
tasks, rules on questions, reviews and merges. Lane sessions never merge, push or open PRs.

## How a lane session works
1. Message the controller (SendMessage to the id above): "<your session name> ready for a task". You get a lane and a
   task id from the table below. Read this whole file first, then the project rules: `CLAUDE.md`, `docs/DESIGN_SPEC.md`
   and the user's commit rules (no attribution, no task ids or plan names in commits, plain ASCII, imperative subject).
2. Work only in your lane's worktree, on its branch (table below). Never switch branches, rebase, push, or touch
   `D:\Projects\PathFinder` (the user's checkout) or another lane's worktree.
3. Tasks marked **proposal first**: before writing code, send the controller a short proposal (what changes on screen,
   copy, states, motion, accessibility, files you will touch). Wait for "approved" or changes. Everything else: start.
4. Report each task with SendMessage: status (DONE, DONE_WITH_CONCERNS, BLOCKED, NEEDS_CONTEXT), commits (short SHA +
   subject), test count, what you checked on the phone (screenshot names), open questions. Write the full report to
   `D:\Projects\PathFinder-worktrees\reports\<task id>.md`. Then ask for the next task.
5. Ask the controller instead of guessing whenever a rule below does not settle something.

## Lanes
| Lane | Worktree (`D:\Projects\PathFinder-worktrees\...`) | Branch | Tasks, in order |
|---|---|---|---|
| Profile | `p-profile` | `profile-polish` | P1, P2, P3, P4 |
| Saved | `p-saved` | `saved-polish` | S1, S2, S3, S4 |
| Layout | `p-layout` | `layout-fixes` | L1, L2, then L3 (checklist) |
| Controller | `p-control` | `study-ui` | merges, status docs, integration checks, the participant build |
All branches start at `ui-polish` cba1200 (PR #4 merged).

## Shared rules (every lane)
- **Stack:** Kotlin, XML views, ViewBinding, Navigation, Room. No Compose. One shared `AppViewModel`.
- **Look:** tokens only (`res/values{,-night}/colors.xml`); `pf_primary` only behind white content, `pf_accent` for
  text, icons and lines. Copy: sentence case, active voice, no exclamation marks, no arrows in button text, no "·"-joined
  meta, typographic apostrophe (’). Every user-visible string in `strings.xml`.
- **Motion and haptics:** values only from `ui/Motion.kt`, haptics only through `View.feel(Feel)`. Every motion checks
  `motionEnabled()` and shows the final state at once when animations are removed. One spring per moving property;
  exits faster than entrances; no layout that jumps (reserve space or cross-fade). Read DESIGN_SPEC "Motion" first.
- **Accessibility floor:** 48dp targets, labelled icon buttons, state not by colour alone, one announcement per change,
  headings marked, works at 200% text and 360dp wide, light and dark.
- **Files you may not change without asking the controller:** `AppViewModel.kt`, `MainActivity.kt`, `ui/Motion.kt`,
  `values/styles.xml`, `values/themes.xml`, `values*/colors.xml`, `nav_graph.xml`, anything in `data/` except a new
  DAO query, and any Room entity or migration (participants' data must survive the update; a schema change is a no).
  Ask first and say why; the controller may make the shared change itself so two lanes do not collide.
- **Strings:** Profile adds its strings directly after `profile_up_to_date`; Saved adds its strings at the end of the
  file after `history_same`; Layout adds none without asking. A short comment heads each group, named by feature.
- **Tests:** a pure decision (what a row shows, which status applies, when a section collapses) goes in an `internal`
  function with a JVM test written first (RED, then GREEN). Before reporting: full
  `bash /d/Projects/PathFinder-worktrees/gradle-slot.sh "<lane>" ./gradlew --console=plain assembleDebug testDebugUnitTest lintDebug`
  with `export JAVA_HOME="$HOME/.jdks/jbr-21.0.11"` first. 0 lint errors. Never more than two Gradle builds machine-wide
  (the slot script enforces it).
- **The phone** (the user's Samsung SM-A566B, Android 17, serial `adb-R5GL32W3XBR-dln15x._adb-tls-connect._tcp`) is the
  only test device. One session at a time:
  `timeout 1200 bash /d/Projects/PathFinder-worktrees/emulator-lock.sh take "<lane> <task>"`, then
  `... emulator-lock.sh release "<lane> <task>"` (the lock now guards the phone; holds under 15 min). Install with
  `adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk` (keeps the user's data). Never `pm clear`,
  never uninstall, never change Wi-Fi, airplane mode or mobile data. Font scale, dark mode and animation scales may be
  changed for a check and must be put back as found (font_scale 0.9, dark mode on, scales 1). Screenshots with
  `tools/ui_walk.py` from `D:\Projects\PathFinder-worktrees\b9-matrix` (set `ANDROID_SERIAL` to the phone; use only
  `shot`, `tap`, `find`, `dump`, `swipe`, `back`, `jank`; never `walk`, which clears the app). The phone may lock: if
  `dumpsys window` shows `isKeyguardShowing=true`, release the lock and tell the controller; never try to unlock it.
- **Commits:** one change per commit, subject about 50 characters, body only when the reason is not obvious.

## Tasks
### Profile lane
**P1 Status instead of a disabled slab (proposal first).** Today, when nothing has changed, the biggest thing on Profile
is a grey disabled "Update my matches" with "Your matches already use these answers" under it. Replace it with a quiet
status row under the card (check icon, "Your matches use these answers", the run date as Saved writes it). When the
answers differ from the run, the row becomes "Your answers changed since your matches on 19 Oct" and the primary
"Update my matches" appears, cross-fading in with reserved space. The other reasons (answers missing, too few skills,
offline) keep a disabled button with its reason, because there the student has something to fix. Keep the
`updateBlocker` order and the study rule (`runPredatesStudy`). Pure function for "which state", tested.

**P2 Rows you can tap.** Each answer row (education, years) is one 48dp+ target that opens editing, with "Change"
kept as the visible affordance at the end; the skills section header the same. TalkBack reads one stop per row:
"Education, At university, no degree yet, Change". Press feedback with the existing soft press. No extra haptic.

**P3 All skills, in place.** The "+N more" chip expands the chip group to every pick in pick order and offers "Show
fewer" (the Skills screen's show-all pattern: only the extra chips are added or removed, polite status line). Under
the chips, one muted line counts picks by tab: "4 languages, 2 databases, 4 tools and 3 frameworks" (plurals, tabs with
0 left out).

**P4 About PathFinder and study status (proposal first).** A last section, "About PathFinder": app version
(`BuildConfig.VERSION_NAME`), the model version of the latest run, "Compared with 120,450 developer profiles" (catalog
`train_rows`), the data credits (Stack Overflow Developer Survey 2023 to 2025, ODbL; O*NET 31.0 under CC BY 4.0, as on
Career family), and a text button "How to read your scores" that opens the existing score sheet. In study builds the
joined study card adds a sync line from Room: "Everything is sent to the PathFinder team" or "3 answers waiting to send"
(counts of rows with `syncedAt IS NULL` under the code; a new DAO query is allowed, no schema change). This line lets
the team check a participant before they leave without opening the database (README "Running a study session" step 4
changes accordingly; the controller edits the README).

### Saved lane
**S1 Saved families that stay current (proposal first).** Each saved family shows its score on the latest run as the
main line ("70% on your latest run", as the design reference has it) and the change since saving as a second line ("Up
6 points since you saved it", "Down 4 points ...", "Same as when you saved it"). A family missing from the latest
results keeps "64% when you saved it". Pure function from (saved score, latest results) to the two lines, tested. When
there are runs but nothing saved, a short soft hint replaces the empty space: "Save a family from its page to keep it
here." Add a "Saved families" heading above the list (marked as a heading).

**S2 Open an earlier run.** Each row of "How your matches moved" opens a bottom sheet for that run, offline, from the
stored `resultsJson` and `profileJson`: date, "Based on N skills, <education> and Y years of coding", all six families
with their scores on a small route (reuse the existing stop drawables and row look; no new drawing code if the
existing pieces do), and the skills as static chips. The sheet follows `ScoreSheet.kt` (full height, Close, scrolls at
large text, headings marked, no slide with animations removed). The row gets a chevron and its description stays.

**S3 Movement you can read.** Each timeline row adds the top family's change against the run before it: "Up 12 points"
/ "Down 3 points" in caption size, accent colour, with an up or down icon that TalkBack skips (the text carries it).
Past 5 runs the list shows the newest 5 and "Show all N runs" / "Show fewer runs", the Skills pattern.

**S4 Saved at the edges.** The last control is never under the bottom bar at any scroll position (check
`padForBottomNav` on Saved), the offline banner and "Update my skills" still behave as specced, dark mode, 200% text
at 360dp, and the empty state. Fix what you find; report what you checked with screenshot names.

### Layout lane
**L1 Family names never start a line with "&".** At 200% text the closest-match card breaks "Data" / "& AI". Use the
rule `TextFit.kt` already applies to running text (a no-break space before "&") for family names on the top card, the
rows and the Career family hero, without breaking the "never split inside a word" rule. Extend the existing TextFit
tests.

**L2 Status bar over the Career family buttons.** Scrolled about 160 px, the status bar icons draw over Back and Save
before the status scrim fades in. Make the scrim (or the icons' contrast) take effect as soon as content passes under
the status bar, with no jump at the top. Check light and dark, 100% and 200%.

**L3 Phone checklist for the user.** Write `D:\Projects\PathFinder-worktrees\reports\L3-checklist.md`: a short,
numbered TalkBack and haptics walk the user does themself on the merged build (feedback card focus after each answer,
Profile rows, the Matches banner reason, Skills tabs "Selected" said once or twice, the score sheet and the new run
sheet; haptics on chip pick, save, years hold, a finished match, a failed match). Each step says what to do and what
"right" sounds or feels like. No code.

## After the lanes (controller)
1. Review each task (a review subagent for P1, P4, S1, S2), merge lane branches into `study-ui`, full checks.
2. Phone walk on the merged build: every changed screen, light and dark, 100% and 200%, animations off; frame timing
   on Saved and Profile. With a USB cable (asked of the user): the error state at 200% and the network-change gap.
3. Update CLAUDE.md, ROADMAP, DESIGN_SPEC (sections 7 and 8, Motion) and README for what shipped; versionCode 3,
   versionName 0.5.0; PR `study-ui` into `ui-polish` and merge on the user's word; tag `phase2-study-build`.
4. The user walks the L3 checklist.
5. Participant build with the user: they add `pathfinder.studyKey` to `local.properties` (the controller never types
   the key), P00 end to end, the user opens the database firewall for the row check and confirms the P00 delete,
   `pathfinder-0.5.0-study.apk` and its SHA-256 saved outside the repo.

## Timeline
| When | What |
|---|---|
| 4 Nov evening | Lanes start; P1, P4 and S1 proposals ruled on the same evening; L1, L2 done |
| 5 Nov | P1 to P4 and S1 to S4 built, phone-checked and reported; L3 written |
| 6 Nov | Reviews, merges, the controller's phone walk, docs, 0.5.0 PR |
| 7 Nov | The user's checklist walk; participant build and P00 check |
| 8 to 15 Nov | Phase 2 evaluation (team), on that one APK |
Cut line: if P4's study status line or S2's run sheet is not merged by 6 Nov 18:00, it waits until after the
evaluation and the build ships without it. Nothing merges after the participant build until the evaluation ends.

## Not in this plan
Server or model changes, new inputs to the model, Phase C of the UI plan, the Android 9/10 snackbar check (needs a ~1 GB
emulator image and the user's approval).
