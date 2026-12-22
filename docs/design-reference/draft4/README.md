# Draft 4 "living map": design reference

**Status: proposed, awaiting Nehemiah's approval.** Nothing here is built. Draft 3 (`../Route*.dc.html`,
`docs/DESIGN_SPEC.md`) stays the spec for the shipped app until this is approved.

Draft 4 keeps the route map, Space Grotesk and DM Sans, the ink and primary blues, sentence-case copy and the
accessibility floor. It adds what Draft 3 lacked: a line with its own colour and stop shape for each family, depth,
family icons, data graphics drawn in the route language, a reworked Matches that branches, and large-screen layouts.

## How to open it

Double-click `index.html`. Every artboard is one self-contained HTML file (inline CSS and SVG; Google Fonts is the
only request, and system fonts stand in when offline). Each shows the light and the dark phone side by side on a
412 x 915 dp frame. Yellow notes on an artboard are annotations, not UI.

The files are generated. To change one, edit `_build/` (Python 3, standard library only) and run
`python build.py` from `_build`. The build also measures contrast and colour blindness and writes the tables below.

| Artboard | What it shows |
|---|---|
| `home-new.html` | Home for a new student: six equal routes, the flow pulse, how it works, "Build my profile" |
| `home-returning.html` | Home for a returning student: the map drawn from their last run, the movement line |
| `about.html` | About you (step 1 of 4): education, years with quick picks |
| `skills-start.html`, `skills.html` | Skills at 2 picks and at 8: the live strip, suggestions, tray |
| `interests.html` | Interests (step 3 of 4, optional): what the student wants to work with |
| `matches.html`, `matches-row-open.html` | Matches: the trunk with a branch per family; a row opened in place |
| `family-pager.html` | Career family inside a pager, swipe between families |
| `planner.html`, `planner-empty.html` | The route planner: skills as stops and the score with each; empty state |
| `compare.html` | Two families side by side |
| `journey.html` | Journey (was Saved): history chart, saved families, timeline |
| `profile.html`, `privacy.html` | Profile; the privacy and data screen with delete |
| `share-card.html`, `widget.html` | The share image; the 2 x 2 and 4 x 2 widgets |
| `empty-matches.html`, `empty-journey.html`, `error-model.html` | Empty and error states |
| `reduced-motion.html` | What each animated moment shows when animations are removed |
| `xl-skills.html`, `xl-matches.html`, `xl-family.html`, `xl-planner.html` | 200% text: each on arrival and scrolled, light and dark |
| `large-screens.html` | Tablet (1280 x 800, navigation rail, two panes) and an open foldable |
| `local-character.html` | Taste call: two options for local character, labelled as options |
| `system.html` | Every token in both themes, the six lines, shapes, icons, depth and data graphics |

Scores, words and counts on the artboards are **sample data**, marked on each page. Real figures quoted on an
artboard come from `docs/ML_PIPELINE.md` and name their source (for example the Pandas fact on Career family:
2,665 Data & AI developers in the 2024 survey).

## Tokens

Role tokens extend Draft 3's (`res/values/colors.xml`, `values-night`). Unchanged roles keep their Draft 3 values;
new ones are marked.

| Role | Light | Dark | Use |
|---|---|---|---|
| bg | #F0F9FF | #081620 | screen |
| surface | #FFFFFF | #132B3D | cards, inputs |
| raised (new) | #FFFFFF | #17344A | sheets and the open row, one step above surface in dark |
| soft | #E0F2FE | #183A52 | selected rows, trays, note boxes |
| line | #BAE6FD | #27475F | decorative borders and dividers (below 3:1 on purpose; never the only cue) |
| outline (new) | #557F9E | #6A93AF | borders of things you tap or type in (3.6:1 or better on every surface) |
| ink | #0C4A6E | #E2F1FB | headings and body |
| muted | #475569 | #A3B6C4 | secondary text |
| accent | #0369A1 | #6CC6F2 | text, icons and lines on screens and cards |
| primary | #0369A1 | #0B6FAB | flat fills behind white content |
| primary-deep | #0B5E8E | #0A5C8F | buttons on primary fills |
| grad-a / grad-b (new) | #0B70AC / #075A8C | #0C70AC / #09527F | the closest-match card and hero, a two-stop fill |
| on-primary / -muted / -soft | #FFFFFF / #F0F9FF / #E0F2FE | same | text on primary fills |
| banner | #0C4A6E | #15405E | offline banner, snackbars |
| route-light | #BAE6FD | #2E5D7C | dotted empty-state route, future steps |
| grid | #E3F0F9 | #1A3447 | ghost lines on the map |
| trunk (new) | #64748B | #8CA0B3 | the student's own line before it branches |
| casing (new) | #FFFFFF | #132B3D | the gap drawn under a line where it crosses another |
| track (new) | #E0F2FE | #183A52 | empty part of an effect bar (Career family) |
| green / green-bg / green-ink / green-icon | #15803D / #DCFCE7 / #14532D / #15803D | #1C8A47 / #103224 / #9BEDBB / #5ADB8E | skills you have, done steps |
| disabled / disabled-ink | #E2EAF0 / #56657A | #1B2D3C / #8497A6 | disabled buttons |
| danger / danger-bg (new) | #B42318 / #FEF3F2 | #FDA29B / #3A1A1A | delete my data, the model error |

## Family lines

Each family has a colour, a stop shape and an icon, so a line is never told apart by colour alone. Lines and stops
are one size everywhere; the closest family's stop is filled and glows, which marks rank, not amount.

| Family | Light | Dark | Stop | Icon |
|---|---|---|---|---|
| Data & AI | #6D29DC | #AF99F6 | diamond | rising chart line |
| DevOps & cloud | #066444 | #48E5BF | square | cloud with an up arrow |
| Game & graphics | #C1215D | #F473B6 | triangle | game controller |
| Mobile development | #B15106 | #F9BE24 | capsule | phone |
| Systems & embedded | #283B52 | #CBD6E4 | hexagon | chip |
| Web development | #0369A1 | #6CC6F2 | circle | browser window |

The colours were tuned from the plan's first candidates, which failed the colour-blind check (light 6.2, dark 5.9).
A search held every colour within reach of its candidate hue, kept 4.5:1 on bg, surface and soft, and pushed the
closest simulated pair to at least 12. Web keeps the app's own accent.

Mobile's stop is a capsule rather than the plan's rounded square: at 10 to 14 dp the rounded square reads as
DevOps's square. This is a taste call (below).

## One score, one form

A family's score is shown once, in one form: the number with its calibrated word beside it ("44%" then "Partial",
on one baseline; TalkBack reads "44 percent, partial resemblance"). Nothing else encodes it: no track bars, no line
weight, no stop size. The reason line under a family names skills ("C and C++ would count most here") and never
restates the score. This holds on Matches, the Career family hero, Compare, Journey, the share card, the widgets,
returning Home, the planner and the large-screen layouts. Where space is short (the 4 x 2 widget, 200% text) the
word may drop below the number, never away. The words and their bands are placeholders until `calibration.json`
version 2 fixes them (X2). Charts are the exception by nature: Journey's history chart plots scores over time.

## Type, shape and depth

- Space Grotesk Bold: hero 36/40, display 30/36, title 20/26, numbers 18 to 40 (tabular). Medium: section 18/24.
  DM Sans Regular, Medium and SemiBold: body 16/24, small 14/20, caption 13/18. Big headings track at -0.03em and
  wrap balanced. No size under 13.
- Radii as Draft 3 (buttons 16, panels 20, rows 16, hero 28, chips pill). Gutter 24, 4/8 grid, 48 dp targets.
- Depth: the closest-match card and the Career family hero use the grad-a to grad-b fill with a soft inner light
  at the top; lines are cased (a 3 dp casing in the surface colour under each line) so crossings read; the current
  stop has a radial glow in its line colour; light cards keep Draft 3's blue-tinted shadow, dark cards a lighter
  surface plus a 1 dp line.

## Components

- **Route map** (Home, returning Home, share card, widget): branches leave a shared trunk at 45 degrees and end in
  the family's stop beside its label. Labels are real text, so they never collide at large sizes.
- **Matches route**: a neutral trunk (the student's own line) runs down the left; each family leaves it on a short
  branch in its own colour to its stop. This is the fix for the 13 Oct "metaphor gap": families read as different
  destinations from one origin, not as stops on one line. The closest-match card has the gradient fill; each other
  row carries the icon and name, then the score (number with its word), then the reason line.
- **Live strip** (Skills): from three picks, a strip of the six family stops that grow and shrink with each
  family's live score, with a quiet "Closest so far: Data & AI." line. No percentages before a run.
- **Suggestions** (Skills): "Often used with Python." chips, read from the catalog's co-occurrence, not the model.
- **Effects** (Career family): the skills that move this family most, as short bars in the family's colour.
- **Planner**: the skills worth adding as stops on the family's line, each with its gain in points, the share of the
  family that uses it, Learning or Done, and a guide link, ending at the family's score with every stop; a caption
  says the points are resemblance, not job odds. Done adds the skill to the answers and offers "Update my matches".
- **History chart** (Journey): one line per family over runs, ending in its stop; the four families under 10% are
  grouped and labelled once so the chart stays readable.
- **Pager dots**: the family shapes in white, the current one filled.
- **Navigation**: Matches, Journey, Profile (Material 3 navigation bar; a rail on large screens). Home is a start
  screen without the bar.

## Motion storyboard

Every value comes from `ui/Motion.kt` or is a proposed addition, marked **new**. All motion obeys
`motionEnabled()`; the "Removed" column is what shows instead (also on `reduced-motion.html`). Haptics never depend
on animations.

Proposed additions to `object Motion`: `LIVE` Spring(500, 0.85) for the live strip; `CONTAINER` 400 ms for the card
to hero transform; `BACK_SCALE` 0.9, the predictive-back preview scale; `REPLAY_STEP` 400 ms per run in Journey's
replay; `FLOW` 2400 ms for one pulse along the Home routes, played twice then resting; pager parallax factor 0.5.
Proposed additions to `Feel`: `LEAD` (a family takes the lead on the live strip; `SEGMENT_TICK`) and `ARRIVE`
(results ready; `CONFIRM`, falling back to it where the new effect is missing).

| Moment | Trigger | Duration and curve | Haptic | Removed |
|---|---|---|---|---|
| Home flow pulse | Home shown to a new student | `FLOW` along each route, `ROUTE_STAGGER` apart, `STANDARD`; twice, then still | none | routes drawn, no pulse |
| Returning map draw | Home shown with a run | each branch `ROUTE_DRAW`, `ROUTE_STAGGER` apart, `EMPHASIZED_DECELERATE`; stops pop on `POP` | none | map drawn |
| Live strip | a skill picked or removed (from three picks) | stops resize on `LIVE`; "Closest so far" cross-fades (`QUICK_EXIT` / `EFFECT`) | `LEAD` when the leader changes | stops jump to size |
| Suggestion swap | the suggestion set changes | out `QUICK_EXIT`, in `EFFECT` | none | swapped at once |
| Interest tick | an interest chip picked | check pops from 0.6 on `POP`, fill over `EFFECT` | `TOGGLE_ON` / `TOGGLE_OFF` | state set at once |
| Matches reveal | results arrive | trunk `TRUNK`, each branch `ROUTE_DRAW` from the trunk as it passes, stop `POP`, score `COUNT` | `ARRIVE` | results shown, "Your map is ready" announced |
| Card to hero | "Explore this route" or a row's "Open details" | container transform over `CONTAINER`, `EMPHASIZED` | none | cut |
| Predictive back | back swipe from Career family | the page scales to `BACK_SCALE` with the finger; release under the threshold springs back on `SETTLE` | none | system default |
| Pager swipe | swipe between families | page follows the finger; hero art at 0.5 parallax; dot on `SLIDE` | `SEGMENT` on settle | page changes at once |
| Effect bars | Career family arrives | each bar grows over `ENTER`, `STAGGER_DETAIL` apart | none | bars at length |
| Planner stop | Learning or Done tapped | stop pops on `POP`; the total rolls like the years odometer (`VALUE_IN`); Done shows a snackbar with "Update my matches" | `TOGGLE_ON` / `TOGGLE_OFF` | total set at once |
| Compare draw | Compare opens | both lines `ROUTE_DRAW`, `ROUTE_STAGGER` apart | none | drawn |
| Journey chart | Journey arrives | lines draw left to right over `TRUNK`, end stops `POP` | none | drawn |
| Replay | "Replay my journey" | one run per `REPLAY_STEP`, lines extend, the leader's stop glows | `SEGMENT` per run | final chart, with a list of runs |
| Delete all my data | the confirm button in the dialog | dialog closes `EXIT`, screen fades through to Home `SCREEN` | `CONFIRM` | cut |

## Accessibility

- Text contrast 4.5:1 or better and lines and control outlines 3:1 or better in both themes, measured (tables
  below). `line` and `route-light` are decorative and under 3:1 by design; nothing relies on them alone (future
  steps also say "Step n of 4", dividers sit between content that is already grouped).
- State never by colour alone: family = colour + shape + icon + name; picked = check; done = check + word;
  trend = arrow + words ("Up 6 points").
- Every family pair stays at least 12.0 apart (CIELAB delta E 1976) under simulated protanopia, deuteranopia and
  tritanopia (Machado 2009, full severity), in both themes.
- TalkBack: each Matches row reads as one item ("Data & AI, 44 percent, partial resemblance, collapsed"); the maps
  read once as a sentence listing the families in order; charts have a text summary and the replay has a list
  alternative; the live strip announces the leader only when it changes (polite).
- 48 dp targets including pager dots (the dots row is one 48 dp slider), planner buttons and widget actions.
- The Skills hint's "right about 6 times in 10" is sample copy: the real figure must come from calibration.json
  version 2 for the number of skills picked.
- Large text: names never split inside a word; the Draft 3 rules carry over (score under the name when it will not
  fit, "&" joined to the word before it). The `xl-` artboards draw 200% for Skills, Matches, Career family and the
  planner, with sizes close to Android 14's non-linear scaling: what wraps (names, subtitles, button labels, the
  snackbar), what stacks (row parts, effect rows, Learning and Done, the two planner scores) and what scrolls away
  (Skills header while search and tabs stay pinned; the Career family hero, which keeps its fixed height only up to
  130%). Skills' tabs and picks tray scroll sideways; the live strip gives way to its text hint from 130%.
- Reduced motion: every moment has a final state (table above, `reduced-motion.html`).

## Measured contrast and colour blindness

<!-- contrast:start -->
| Theme | Vision | Closest pair | Delta E 1976 | CIEDE2000 |
|---|---|---|---|---|
| Light | normal | Systems & embedded and Web development | 27.8 | 18.1 |
| Light | protanopia | Game & graphics and Systems & embedded | 12.1 | 8.8 |
| Light | deuteranopia | DevOps & cloud and Game & graphics | 12.9 | 11.2 |
| Light | tritanopia | DevOps & cloud and Web development | 12.0 | 9.4 |
| Dark | normal | Systems & embedded and Web development | 27.4 | 16.6 |
| Dark | protanopia | Game & graphics and Web development | 19.2 | 14.6 |
| Dark | deuteranopia | Data & AI and Web development | 12.2 | 5.7 |
| Dark | tritanopia | DevOps & cloud and Web development | 12.1 | 7.0 |

#### Light: text (floor 4.5:1), lowest 4.66:1 (on_primary_soft on grad_a)

| Text | On | Hex | Ratio |
|---|---|---|---|
| ink | bg | #0C4A6E on #F0F9FF | 8.87 |
| ink | surface | #0C4A6E on #FFFFFF | 9.46 |
| ink | raised | #0C4A6E on #FFFFFF | 9.46 |
| ink | soft | #0C4A6E on #E0F2FE | 8.24 |
| muted | bg | #475569 on #F0F9FF | 7.11 |
| muted | surface | #475569 on #FFFFFF | 7.58 |
| muted | raised | #475569 on #FFFFFF | 7.58 |
| muted | soft | #475569 on #E0F2FE | 6.60 |
| accent | bg | #0369A1 on #F0F9FF | 5.57 |
| accent | surface | #0369A1 on #FFFFFF | 5.93 |
| accent | raised | #0369A1 on #FFFFFF | 5.93 |
| accent | soft | #0369A1 on #E0F2FE | 5.17 |
| on_primary | grad_a | #FFFFFF on #0B70AC | 5.35 |
| on_primary | grad_b | #FFFFFF on #075A8C | 7.37 |
| on_primary | primary | #FFFFFF on #0369A1 | 5.93 |
| on_primary_soft | grad_a | #E0F2FE on #0B70AC | 4.66 |
| on_primary_soft | grad_b | #E0F2FE on #075A8C | 6.42 |
| on_primary_soft | primary | #E0F2FE on #0369A1 | 5.17 |
| on_primary_muted | grad_a | #F0F9FF on #0B70AC | 5.02 |
| on_primary_muted | grad_b | #F0F9FF on #075A8C | 6.91 |
| on_primary_muted | primary | #F0F9FF on #0369A1 | 5.57 |
| green_ink | green_bg | #14532D on #DCFCE7 | 8.30 |
| disabled_ink | disabled | #56657A on #E2EAF0 | 4.88 |
| on_primary | banner | #FFFFFF on #0C4A6E | 9.46 |
| #BAE6FD | banner | #BAE6FD on #0C4A6E | 7.13 |
| danger | surface | #B42318 on #FFFFFF | 6.57 |
| danger | bg | #B42318 on #F0F9FF | 6.17 |
| #0369A1 | #FFFFFF | #0369A1 on #FFFFFF | 5.93 |

#### Light: lines, stops and control outlines (floor 3:1), lowest 3.72:1 (outline on soft)

| Line | On | Hex | Ratio |
|---|---|---|---|
| l_data | bg | #6D29DC on #F0F9FF | 6.56 |
| l_data | surface | #6D29DC on #FFFFFF | 7.00 |
| l_data | raised | #6D29DC on #FFFFFF | 7.00 |
| l_data | soft | #6D29DC on #E0F2FE | 6.10 |
| l_devops | bg | #066444 on #F0F9FF | 6.76 |
| l_devops | surface | #066444 on #FFFFFF | 7.21 |
| l_devops | raised | #066444 on #FFFFFF | 7.21 |
| l_devops | soft | #066444 on #E0F2FE | 6.28 |
| l_game | bg | #C1215D on #F0F9FF | 5.41 |
| l_game | surface | #C1215D on #FFFFFF | 5.76 |
| l_game | raised | #C1215D on #FFFFFF | 5.76 |
| l_game | soft | #C1215D on #E0F2FE | 5.02 |
| l_mobile | bg | #B15106 on #F0F9FF | 4.87 |
| l_mobile | surface | #B15106 on #FFFFFF | 5.19 |
| l_mobile | raised | #B15106 on #FFFFFF | 5.19 |
| l_mobile | soft | #B15106 on #E0F2FE | 4.52 |
| l_systems | bg | #283B52 on #F0F9FF | 10.72 |
| l_systems | surface | #283B52 on #FFFFFF | 11.43 |
| l_systems | raised | #283B52 on #FFFFFF | 11.43 |
| l_systems | soft | #283B52 on #E0F2FE | 9.96 |
| l_web | bg | #0369A1 on #F0F9FF | 5.57 |
| l_web | surface | #0369A1 on #FFFFFF | 5.93 |
| l_web | raised | #0369A1 on #FFFFFF | 5.93 |
| l_web | soft | #0369A1 on #E0F2FE | 5.17 |
| trunk | bg | #64748B on #F0F9FF | 4.46 |
| trunk | surface | #64748B on #FFFFFF | 4.76 |
| trunk | raised | #64748B on #FFFFFF | 4.76 |
| trunk | soft | #64748B on #E0F2FE | 4.15 |
| outline | bg | #557F9E on #F0F9FF | 4.01 |
| outline | surface | #557F9E on #FFFFFF | 4.27 |
| outline | raised | #557F9E on #FFFFFF | 4.27 |
| outline | soft | #557F9E on #E0F2FE | 3.72 |
| accent | bg | #0369A1 on #F0F9FF | 5.57 |
| accent | surface | #0369A1 on #FFFFFF | 5.93 |
| accent | raised | #0369A1 on #FFFFFF | 5.93 |
| accent | soft | #0369A1 on #E0F2FE | 5.17 |
| green_icon | bg | #15803D on #F0F9FF | 4.70 |
| green_icon | surface | #15803D on #FFFFFF | 5.02 |
| green_icon | raised | #15803D on #FFFFFF | 5.02 |
| green_icon | soft | #15803D on #E0F2FE | 4.37 |
| on_primary | grad_a | #FFFFFF on #0B70AC | 5.35 |
| danger | surface | #B42318 on #FFFFFF | 6.57 |

#### Dark: text (floor 4.5:1), lowest 4.66:1 (on_primary_soft on grad_a)

| Text | On | Hex | Ratio |
|---|---|---|---|
| ink | bg | #E2F1FB on #081620 | 15.89 |
| ink | surface | #E2F1FB on #132B3D | 12.64 |
| ink | raised | #E2F1FB on #17344A | 11.20 |
| ink | soft | #E2F1FB on #183A52 | 10.31 |
| muted | bg | #A3B6C4 on #081620 | 8.77 |
| muted | surface | #A3B6C4 on #132B3D | 6.97 |
| muted | raised | #A3B6C4 on #17344A | 6.18 |
| muted | soft | #A3B6C4 on #183A52 | 5.69 |
| accent | bg | #6CC6F2 on #081620 | 9.60 |
| accent | surface | #6CC6F2 on #132B3D | 7.63 |
| accent | raised | #6CC6F2 on #17344A | 6.76 |
| accent | soft | #6CC6F2 on #183A52 | 6.23 |
| on_primary | grad_a | #FFFFFF on #0C70AC | 5.34 |
| on_primary | grad_b | #FFFFFF on #09527F | 8.32 |
| on_primary | primary | #FFFFFF on #0B6FAB | 5.42 |
| on_primary_soft | grad_a | #E0F2FE on #0C70AC | 4.66 |
| on_primary_soft | grad_b | #E0F2FE on #09527F | 7.25 |
| on_primary_soft | primary | #E0F2FE on #0B6FAB | 4.72 |
| on_primary_muted | grad_a | #F0F9FF on #0C70AC | 5.01 |
| on_primary_muted | grad_b | #F0F9FF on #09527F | 7.80 |
| on_primary_muted | primary | #F0F9FF on #0B6FAB | 5.08 |
| green_ink | green_bg | #9BEDBB on #103224 | 10.12 |
| disabled_ink | disabled | #8497A6 on #1B2D3C | 4.68 |
| on_primary | banner | #FFFFFF on #15405E | 10.90 |
| #BAE6FD | banner | #BAE6FD on #15405E | 8.21 |
| danger | surface | #FDA29B on #132B3D | 7.51 |
| danger | bg | #FDA29B on #081620 | 9.44 |
| #0369A1 | #FFFFFF | #0369A1 on #FFFFFF | 5.93 |

#### Dark: lines, stops and control outlines (floor 3:1), lowest 3.63:1 (outline on soft)

| Line | On | Hex | Ratio |
|---|---|---|---|
| l_data | bg | #AF99F6 on #081620 | 7.60 |
| l_data | surface | #AF99F6 on #132B3D | 6.05 |
| l_data | raised | #AF99F6 on #17344A | 5.36 |
| l_data | soft | #AF99F6 on #183A52 | 4.93 |
| l_devops | bg | #48E5BF on #081620 | 11.55 |
| l_devops | surface | #48E5BF on #132B3D | 9.19 |
| l_devops | raised | #48E5BF on #17344A | 8.14 |
| l_devops | soft | #48E5BF on #183A52 | 7.50 |
| l_game | bg | #F473B6 on #081620 | 6.96 |
| l_game | surface | #F473B6 on #132B3D | 5.54 |
| l_game | raised | #F473B6 on #17344A | 4.90 |
| l_game | soft | #F473B6 on #183A52 | 4.52 |
| l_mobile | bg | #F9BE24 on #081620 | 10.84 |
| l_mobile | surface | #F9BE24 on #132B3D | 8.62 |
| l_mobile | raised | #F9BE24 on #17344A | 7.64 |
| l_mobile | soft | #F9BE24 on #183A52 | 7.03 |
| l_systems | bg | #CBD6E4 on #081620 | 12.46 |
| l_systems | surface | #CBD6E4 on #132B3D | 9.91 |
| l_systems | raised | #CBD6E4 on #17344A | 8.78 |
| l_systems | soft | #CBD6E4 on #183A52 | 8.09 |
| l_web | bg | #6CC6F2 on #081620 | 9.60 |
| l_web | surface | #6CC6F2 on #132B3D | 7.63 |
| l_web | raised | #6CC6F2 on #17344A | 6.76 |
| l_web | soft | #6CC6F2 on #183A52 | 6.23 |
| trunk | bg | #8CA0B3 on #081620 | 6.80 |
| trunk | surface | #8CA0B3 on #132B3D | 5.41 |
| trunk | raised | #8CA0B3 on #17344A | 4.79 |
| trunk | soft | #8CA0B3 on #183A52 | 4.41 |
| outline | bg | #6A93AF on #081620 | 5.59 |
| outline | surface | #6A93AF on #132B3D | 4.45 |
| outline | raised | #6A93AF on #17344A | 3.94 |
| outline | soft | #6A93AF on #183A52 | 3.63 |
| accent | bg | #6CC6F2 on #081620 | 9.60 |
| accent | surface | #6CC6F2 on #132B3D | 7.63 |
| accent | raised | #6CC6F2 on #17344A | 6.76 |
| accent | soft | #6CC6F2 on #183A52 | 6.23 |
| green_icon | bg | #5ADB8E on #081620 | 10.43 |
| green_icon | surface | #5ADB8E on #132B3D | 8.30 |
| green_icon | raised | #5ADB8E on #17344A | 7.35 |
| green_icon | soft | #5ADB8E on #183A52 | 6.77 |
| on_primary | grad_a | #FFFFFF on #0C70AC | 5.34 |
| danger | surface | #FDA29B on #132B3D | 7.51 |

<!-- contrast:end -->

## Design review scores

Scored with the Impeccable critique (Nielsen heuristics, 0 to 4 each) and native audit (five dimensions, 0 to 4)
on the artboards, against the 13 Oct review of the shipped app (`docs/ui-review/2026-10-13/`). The native path
has no automated detector, so these are design-review scores. Behaviour only a running build shows (TalkBack
order, frame timing) is judged from the spec, not measured. Round 1 is the first pass; round 2 re-ran the same
rubric after the one-score rule and the 200% artboards.

| Nielsen heuristic | 13 Oct | Round 1 | Round 2 | Why (round 2) |
|---|---|---|---|---|
| Visibility of system status | 3 | 4 | 4 | live strip while picking, honest steps, sync and offline lines, "Matched on" dates |
| Match with the real world | 3 | 4 | 4 | branches from one origin fix the metaphor gap; resemblance words beside numbers |
| User control and freedom | 2 | 3 | 3 | Undo on removes, Learning/Done reversible, change answers from anywhere, delete behind a confirm; planner Done has no undo in its snackbar |
| Consistency and standards | 3 | 4 | 4 | one route grammar for maps, rows, planner, charts, share card and widget; one score form everywhere |
| Error prevention | 3 | 3 | 3 | disabled actions say why; delete asks first; planner says "not job odds" |
| Recognition rather than recall | 3 | 4 | 4 | icon + shape + name everywhere a family appears; suggestions on Skills |
| Flexibility and efficiency | 2 | 3 | 3 | search aliases, planner, compare, widget, tablet two-pane |
| Aesthetic and minimalist design | 3 | 3 | 4 | each score shown once; lines and stops one size; reasons name skills instead of repeating the score |
| Error recovery | 3 | 3 | 3 | model error offers earlier results and the store; copy blames nothing the student did |
| Help and documentation | 2 | 3 | 3 | the score sheet, privacy screen and calibrated words; no first-run tour (not wanted) |
| **Total** | **27/40** | **34/40** | **35/40** | target 36 |

| Native audit | 13 Oct | Round 1 | Round 2 | Why (round 2) |
|---|---|---|---|---|
| Accessibility | 2 | 4 | 4 | measured contrast in both themes, colour-blind check, shape + icon + text, 48 dp, TalkBack wording |
| Performance | 3 | 3 | 3 | glows, gradients and cased strokes cost draws; hot paths kept to transform, alpha and canvas, but nothing is measured yet |
| Theming | 3 | 4 | 4 | every role in both themes, new roles named, all pairs measured |
| Platform conformance | 2 | 3 | 3 | Material 3 bar and rail, predictive back, container transform, widgets, system share; the step header and pager dots stay custom |
| Adaptivity | 2 | 3 | 4 | 200% text drawn for the four densest screens; tablet two-pane with rail and an open foldable, status bar clear of the rail |
| **Total** | **12/20** | **17/20** | **18/20** | target 18 |

Fixed in round 2: each score shown once (the number with its word) on every artboard that showed it; lines and
stops one size; reason lines that repeated "little overlap" now name skills; four 200% artboard pairs; the tablet
and foldable status bar over the rail and panes; the foldable and tablet heroes, which still showed a bare number;
the Career family description running into the hero's edge. Round 1 fixes: the Matches row-open note over Compare,
the share card cutting off "Systems & embedded", Matches rows overlapping the closest card, the Planner caption over
"You", Career family annotations over Save, Journey axis labels, the widget's stops past its edge, and a coloured
glow under dark cards (now a neutral shadow).

What still stands between round 2 and 36/40, none of it fixable on artboards without a taste call or a build:
- **User control (3) and error prevention (3):** the planner's Done adds a skill to the answers and its snackbar
  offers "Update my matches", not Undo. Material allows one snackbar action; choosing which is a product call.
- **Error recovery (3) and help (3):** judged from copy; they need the running app (TalkBack order, the score sheet
  in use) to score higher honestly.
- **Performance (3):** glows and casings must be measured with `gfxinfo` on the Galaxy at the first build; drop the
  glow before the casing if frames slip.

## Deviations from the plan

- Mobile stop is a capsule, not a rounded square (reads as DevOps at small sizes).
- New tokens: outline (control borders that reach 3:1), trunk, casing, track, raised, grad-a/-b, danger.
- Matches branches from a neutral trunk instead of one line through all families.
- Saved is renamed Journey; the bar reads Matches, Journey, Profile. Home is a start screen without the bar.
- Onboarding has four steps (About you, Skills, Interests, then matching) because Interests is new.

## Taste calls for Nehemiah

1. The six line colours and shapes (all pass the checks; the hues are a choice).
2. Mobile's stop: capsule (drawn) or the plan's rounded square.
3. Local character: option A (matatu route plates on the map), option B (copy only: "stages" for stops), or
   neither. Shown side by side on `local-character.html`.
4. The resemblance words (Strong, Partial, Slight, Little overlap yet) and their bands are placeholders until
   calibration v2 fixes them.
5. Home's note now says answers never leave the phone (true for the on-device engine). The team should approve the
   wording, and the study build keeps its own line.
6. Kiswahili copy is not drawn; decide whether it is in scope for the public release.
