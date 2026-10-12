# First message to paste into Claude Code

Open Claude Code in `D:\My Projects\PathFinder`, then paste:

---
Read CLAUDE.md and everything in docs/ first, then give me a short summary of the project so I know you have the context.

Then do this, one step at a time, telling me what you changed:
1. Set up the Gradle wrapper for Gradle 8.9 (the project has none), then run `gradlew assembleDebug`.
   Fix any compile or resource errors without changing the design, colours, fonts, copy or screen structure in
   docs/DESIGN_SPEC.md. If something in the spec can't be built as written, ask me before deviating.
2. If Android Studio is installed, open the project in it. If an emulator is available, install and launch the app and
   walk through every screen and state listed in docs/DESIGN_SPEC.md; list anything that looks wrong compared with the
   reference files in docs/design-reference/.
3. Set up a Python venv in ml/, install requirements, and tell me how to download the Stack Overflow 2025 survey CSV
   so we can run ml/train.py next.
---
