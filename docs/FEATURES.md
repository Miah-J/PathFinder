# What the app does

## Why I built it

The project started with an interview with Godwin, the Careers Office Administrator at Strathmore. Computing students
often come to the office asking which specialisation to pursue, and the office helps them by talking it through: what do you want
to do, and where are you starting from. There is no questionnaire or assessment behind that conversation. The office
records a student's name, year and course, and has no structured way to relate a student's skills to the roles that
exist in the job market. Students who look for work-based learning guidance late can miss the placements that would
have suited them.

PathFinder is my attempt at a structured starting point for that conversation. It doesn't replace an adviser, and the
app says so: the scores are meant to start a conversation with a careers adviser (in the study version, the Careers
Office), not to close one.

## Two versions of the app

The same code builds two versions, as Gradle product flavours.

| | `study` | `play` |
|---|---|---|
| For | A student study, now over | Everyone, through Google Play later on |
| Version | 0.5.0 | 1.0.0 |
| Where matching happens | On a small API I host | On the phone |
| Internet | Needed for new matches | Never needed; the app doesn't ask for the permission |
| Screens | Welcome, About you, Skills, Matches, Career family, Saved, Profile | The same, plus Interests, the route planner, Compare, a family pager and Journey in place of Saved |
| Look | The route map in blue | The route map with a colour, a stop shape and an icon for each family |
| App id | `ke.ac.strathmore.pathfinder` | `io.github.miah_j.pathfinder` |

The study version is frozen: it was kept unchanged so that every participant would judge the same app. New work goes
into the play version. It has its own id, so both can be installed side by side, and both are called "PathFinder" on the
phone. It is not on Google Play yet.

Development copies of the play version before 1.0.0 were called "PathFinder dev" and had another id
(`ke.ac.strathmore.pathfinder.play`). Version 1.0.0 installs beside such a copy and does not carry over its data.

## Screens

The design treats careers as routes on a transit map, with you as the first stop. The screenshots here and in the README
come from the play version's screenshot tests, so they show made-up sample data.

<p>
  <img src="readme/welcome.png" width="200" alt="Welcome screen with six coloured routes leading from You to each career family">
  <img src="readme/skills.png" width="200" alt="Skills screen with Python, SQL and JavaScript picked and suggestions below the tabs">
  <img src="readme/interests.png" width="200" alt="Interests screen asking what you want to work with next">
  <img src="readme/compare.png" width="200" alt="Compare screen with one route to Data and AI and one to Web development">
  <img src="readme/matches-dark.png" width="200" alt="Matches screen in dark mode">
</p>

- **Welcome** draws six equal routes from "You", one to each family, because nothing is known about you yet. A
  returning user sees "See my matches" instead of "Build my profile".
- **About you** asks for your education and years of coding. Zero years is a fine answer.
- **Skills** has four tabs (languages, databases, tools, frameworks) with 255 options between them, and a search that
  understands short names such as "js", "postgres" or "k8s". You need at least three picks. In the play version a small
  live route shows how the six families move with each pick, and it suggests skills often used with yours.
- **Interests** (play) asks what you want to work with next. It is optional. Your answers help tell apart families that
  use the same tools.
- **Matches** draws the route: your closest family in a card, the other five as stops you can open in place. The play
  version puts a word such as "Partial" or "Strong" beside each score.
- **Career family** has the roles, why it fits you, skills to build next, a "Does this match feel right?" question and
  a plain-text summary you can share with an adviser. In the play version you swipe between the six families, and each
  of your skills shows how many points it adds or takes away.
- **Route planner** (play) lists the skills that would bring a family closest, in order, with the points each one adds
  and how many of that family's developers use it. Mark one as "Learning" or "Done"; "Done" adds it to your answers.
- **Compare** (play) puts two families side by side: the skills that help both, the ones that help only one, and what
  would add most to each.
- **Saved** keeps the families you saved and a timeline of how your matches moved between runs. It works offline.
- **Journey** (play, in place of Saved) opens with a chart of your last twelve runs, one line per family. A sentence under
  it says what happened, such as "Across 7 runs, Data & AI rose from 30% to 44%." Tap a run to find it in the list, or
  replay them all. Runs scored by a different model are kept apart, so a change of model never looks like your progress.
- **Profile** lists the answers behind your matches, lets you change any of them, and offers "Update my matches" once
  they differ from your last run.
- **Privacy and your data** (play) says what is kept on the phone and what Android backup does with it, and deletes all
  of it when you ask.

The app follows the system dark mode, works at 200% text size, labels its controls for TalkBack and shows each screen's
final state at once when "Remove animations" is on. Every colour, size, motion and line of copy is specified in
[DESIGN_SPEC.md](DESIGN_SPEC.md).

## How matching works

You pick skills from the same option lists the Stack Overflow Developer Survey uses. The app turns your answers into the
same columns the model was trained on, and the model returns a score for each of six career families:

- Web development
- Data and AI
- DevOps and cloud
- Systems and embedded
- Mobile development
- Game and graphics

A score says how closely your skills resemble those of working developers in that family. It is not a probability that
you will succeed there, and the app explains this on a "What does this score mean?" sheet.

```mermaid
flowchart LR
    S["Stack Overflow surveys"] --> T["ml/train.py"]
    T --> A["ml/serve.py, the hosted API"]
    T --> X["ml/export_model.py"]
    X --> F["model.pfm and model_wants.pfm, inside the app"]
    A -->|HTTPS| ST["study version"]
    F -->|on the phone| PL["play version"]
    ST --> R["Room database on the phone"]
    PL --> R
```

The play version carries two models as small binary files, about 1 MB each. One is used when you skip Interests, the other
when you answer it, because a skipped question is not the same as "I want none of these". A plain Kotlin engine
([data/engine](../app/src/main/java/ke/ac/strathmore/pathfinder/data/engine)) reads them and gives the same probabilities as
scikit-learn; tests compare the two on saved profiles. Having the model on the phone is also what makes the planner,
Compare and the points on each skill possible: the app adds or removes a skill and scores you again, in under a
millisecond.

Runs, saved families, plans and feedback are kept on the phone in a Room database, so earlier results always open
offline.

## Where the detail is

The models are described in [RESULTS.md](RESULTS.md) and the speed of the engine in [QUALITY.md](QUALITY.md).

## Privacy

- **Play version:** your answers are matched on the phone and the app has no internet permission, so it cannot send them
  anywhere. The planner's "Guide" links open in your browser, after telling you so. "Privacy and your data" on Profile
  lists what is kept and has "Delete everything".
- **Study version:** your answers go to my API over HTTPS to work out the matches. The server doesn't store or log them.
  The one exception is a study participant who enters a study code; see [STUDY.md](STUDY.md).
- **Both:** no account, no ads and no analytics. If Android's own backup is on, the app's database (runs, saved families
  and feedback) is part of your phone's backup. A study code is never backed up.
