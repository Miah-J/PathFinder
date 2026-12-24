# Google Play listing

Copy each text into Play Console as it is. Limits were checked on 23 Dec 2026 against
[Create and set up your app](https://support.google.com/googleplay/android-developer/answer/9859152) and
[Metadata](https://support.google.com/googleplay/android-developer/answer/9898842). `python tools/check_store_listing.py`
counts the characters.

## App name (30)
```text title
PathFinder: Tech Career Match
```
Play already has many apps called Pathfinder, one of them "Pathfinder: Career Navigator", so the bare name would be
hard to find and easy to mix up. The app itself still says PathFinder.

## Short description (80)
```text short
See which tech careers your skills fit and what to learn next. Works offline.
```

## Full description (4000)
```text full
PathFinder compares your skills with developers in the Stack Overflow surveys and shows which kinds of tech work they fit.

Say what you have studied, how long you have been coding and which skills you have. PathFinder scores six career families: data and AI, web development, mobile development, DevOps and cloud, systems and embedded, and game and graphics.

WHAT YOU CAN DO
• See your six matches, each with its score and the skills behind it.
• Watch the scores move as you pick skills.
• Say what you want to work with next, and have it count.
• Open a career family to see its roles, the skills it uses and what each of your skills adds.
• Plan a route: up to five skills that would bring a family closer, each with a free guide.
• Compare two families side by side.
• Save families and see how your matches change over time.

PRIVATE BY DESIGN
PathFinder works out your matches on your phone. It has no account, no ads and no internet permission, so your answers are not sent anywhere. You can delete everything from inside the app.

HOW TO READ THE SCORES
A score says how much your skills look like those of developers who do that work. The models learned from 134,013 developer profiles in the 2023 to 2026 surveys. Most of those people already work in tech, and the surveys do not cover every country equally. Use the scores to start a conversation about your career, not to settle it.

CREDITS
Skill data: Stack Overflow Developer Survey 2023 to 2026, under the Open Database License (ODbL). Demand labels use O*NET 31.0 data from the US Department of Labor (USDOL/ETA) under CC BY 4.0, adapted, and not endorsed by USDOL/ETA. O*NET is a trademark of USDOL/ETA. PathFinder is not affiliated with Stack Overflow.
```

## Release notes for the first version (500)
```text notes
The first public version of PathFinder.
• Match your skills to six tech career families, on your phone and without a connection.
• Plan a route to a family, compare two of them, and keep the ones you like.
• See what is kept on your phone, and delete all of it, in Profile.
```

## Settings
| Field | Answer |
|---|---|
| App or game, free or paid | App, free (a free app cannot become paid later) |
| Category | Education |
| Tags | Pick from Play's list in the console; "Education" and "Career" if offered |
| Contact email | Needed, and shown publicly. Use an address made for the app rather than a personal one |
| Website | https://github.com/Miah-J/PathFinder |
| Privacy policy | The public address of `privacy-policy.html` (see README.md) |

## Pictures
All in `graphics/`, drawn by the app itself (`PlayStoreGraphicsTest`) and exported with `tools/export_store_graphics.py`.

| File | Alt text (140) |
|---|---|
| `icon-512.png` | |
| `feature-1024x500.png` | |
| `phone-1-matches.png` | Six career families as branches of a route map, each with a match score. |
| `phone-2-skills.png` | Picking skills while a strip shows the closest career families. |
| `phone-3-family.png` | A career family with its score and what each skill adds. |
| `phone-4-planner.png` | A route of skills to learn, each with the points it would add. |
| `phone-5-compare.png` | Two career families drawn as two routes with shared skills. |
| `phone-6-interests.png` | Choosing which skills to work with next. |
| `phone-7-matches.png` | The matches in dark mode. |
| `phone-8-privacy.png` | What is kept on the phone, and a button that deletes everything. |
