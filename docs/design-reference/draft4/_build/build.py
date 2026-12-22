"""Builds every Draft 4 artboard into docs/design-reference/draft4/. Run: python build.py"""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from kit import page, both, phone  # noqa: E402
import screens_a as A  # noqa: E402
import screens_b as B  # noqa: E402
import screens_c as C  # noqa: E402
import screens_d as D  # noqa: E402
import contrast  # noqa: E402
from kit import esc  # noqa: E402

OUT = os.path.normpath(os.path.join(os.path.dirname(__file__), ".."))
SAMPLE = "Sample data: scores, words and counts are illustrative, not model output"

# (file, title, intro, boards, tags, notes)
ARTBOARDS = []


def add(file, title, intro, boards, tags=(), notes=""):
    ARTBOARDS.append((file, title, intro, boards, tags, notes))


add("home-new.html", "Home, new user",
    "Six equal routes from You, one per family, each in its line colour and stop shape. Nothing is known yet, so none is emphasised. "
    "One slow pulse runs along each line twice, then the map rests.",
    both(A.home_new), ("Proposed, awaiting Nehemiah's approval", "Note copy depends on the on-device engine (X2); the team confirms it"))
add("home-returning.html", "Home, returning user",
    "A returning user's map is their map: the families in order from the latest run, the closest filled and glowing, and its score shown once below.",
    both(A.home_returning), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("about.html", "About you", "Step 1 of 4 (four stops once Interests is in). Education as a radio list, years as a stepper with quick picks.",
    both(A.about), ("Proposed, awaiting Nehemiah's approval",))
add("skills.html", "Skills with the live strip and suggestions",
    "From three picks the strip's stops grow and shrink with each family's live score. No numbers: numbers belong to a run. "
    "The suggestion row offers skills often used with the latest pick.",
    both(A.skills), ("Proposed, awaiting Nehemiah's approval", SAMPLE + "; the strength figure needs calibration.json version 2"))
add("skills-start.html", "Skills, before three picks",
    "Under three picks the six stops are equal and the hint says how many more are needed. The suggestion row keeps its height, so nothing moves when it fills.",
    both(lambda t: A.skills(t, 2)), ("Proposed, awaiting Nehemiah's approval",))
add("interests.html", "Interests",
    "Optional step after Skills, only if the want-to-work-with model ships (Track M gate G4b passed on 12 Nov). Skipping encodes as asked with nothing ticked.",
    both(A.interests), ("Proposed, awaiting Nehemiah's approval",))
add("matches.html", "Matches",
    "The trunk is neutral, the user's own line. Each family leaves it on a branch in its colour and stop shape, so the families read as alternatives, not stops on one line. Each score shows once, as the number with its calibrated word beside it; lines and stops are one size, and only the closest stop is filled.",
    both(A.matches), ("Proposed, awaiting Nehemiah's approval", SAMPLE + "; resemblance words wait for calibration.json version 2"))
add("matches-row-open.html", "Matches, a row opened",
    "Scrolled. A row opens in place with roles as stops on its own line, the skills the user has, what is worth adding, Compare and Open details.",
    both(A.matches_open), ("Proposed, awaiting Nehemiah's approval", SAMPLE))

add("family-pager.html", "Career family in the pager",
    "Opened from a Matches card by a container transform. Swipe between the six families in rank order; the hero's indicator shows each family's stop shape. "
    "Why it fits you shows what each skill adds, a fact carries its n, and Plan this route opens the Planner.",
    both(B.family_pager, status_on_fill=True), ("Proposed, awaiting Nehemiah's approval", SAMPLE + "; the 2,665 is the real 2024 Data/AI row count, the 71% is not"))
add("planner.html", "Planner",
    "A route from You to the family, one stop per skill with its gain, the share of the family that uses it, a note, Learning or Done, and a link to a free guide. "
    "Done adds the skill to the answers and offers Update my matches; runs stay deliberate.",
    both(B.planner), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("planner-empty.html", "Planner, nothing left to add",
    "When no candidate skill moves the score by more than a point, the route goes straight to the family and says so.",
    both(B.planner_empty), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("compare.html", "Compare two families",
    "Two routes leave You. Skills that help both run as a shared stretch, drawn as a double line; then each branch carries its own skills and best gains. "
    "TalkBack reads three groups: shared, only the first, only the second.",
    both(B.compare), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("journey.html", "Journey (Saved, grown up)",
    "Six lines in their colours, each ending in its stop shape. A sentence carries the chart for everyone. Saved families and runs follow.",
    both(B.journey), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("profile.html", "Profile", "The answers as a card with one Change per row, the wants row once Interests ships, the status row, and the way into Privacy.",
    both(B.profile), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("privacy.html", "Privacy and your data",
    "What stays on the phone, what is never collected, and Delete all my data. The copy holds only for the play build with no server (master plan D10).",
    both(B.privacy), ("Proposed, awaiting Nehemiah's approval", "Copy depends on D10 being verified: no INTERNET permission in the play build"))
add("share-card.html", "Share card",
    "A 1080 x 1350 image drawn on the phone, shown here at 0.4 scale: the map, the top three with words and numbers, the date and the honesty line.",
    f'<div class="board"><div class="board-label">Light</div>{C.share_card("light")}</div><div class="board"><div class="board-label">Dark</div>{C.share_card("dark")}</div>',
    ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("widget.html", "Widget, 2 x 2 and 4 x 2",
    "The closest family with its score, and the six-line map with the top three. Updates when a new run is saved.",
    both(C.launcher), ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("empty-matches.html", "Empty: Matches", "Reachable only before a first run (for example after Delete all my data).",
    both(C.empty_matches), ("Proposed, awaiting Nehemiah's approval",))
add("empty-journey.html", "Empty: Journey", "Before a first run. The dotted route is the empty state's only drawing.",
    both(C.empty_journey), ("Proposed, awaiting Nehemiah's approval",))
add("error-model.html", "Error: the model file is damaged",
    "The play build has no network errors; the one error left is a damaged or missing model asset (Track E, review focus 3). Plain words and a way out, never a crash loop.",
    both(C.error_model), ("Proposed, awaiting Nehemiah's approval",))
add("reduced-motion.html", "Reduced motion: final states",
    "With Remove animations or battery saver on, every screen shows its final state at once and keeps its haptics and announcements. Home and Matches shown.",
    phone("light", A.home_new("light", annotate=False, pulse=False), label="Home, light, animations removed")
    + phone("light", A.matches("light", annotate=False), label="Matches, light, animations removed")
    + phone("dark", A.home_new("dark", annotate=False, pulse=False), label="Home, dark, animations removed")
    + phone("dark", A.matches("dark", annotate=False), label="Matches, dark, animations removed"),
    ("Proposed, awaiting Nehemiah's approval",), C.reduced_motion_note())
XL_TAG = "Type sizes approximate Android 14 non-linear scaling at 200%"
add("xl-skills.html", "Skills at 200% text",
    "On arrival and scrolled. From 130% the header scrolls away while search and tabs stay pinned; from 150% the intro line and the long search hint go; "
    "the live strip gives way to its text hint. Tabs scroll sideways, chips wrap, the picks tray scrolls sideways and keeps its height.",
    D.pair(D.skills_xl_top, D.skills_xl_scrolled), ("Proposed, awaiting Nehemiah's approval", XL_TAG))
add("xl-matches.html", "Matches at 200% text",
    "On arrival and scrolled. Family names wrap but never split a word, and the \"&\" stays with the word before it. The score moves under the name, "
    "with its word beside it. Rows stack name, score and reason; buttons grow taller instead of cutting their labels.",
    D.pair(D.matches_xl_top, D.matches_xl_scrolled), ("Proposed, awaiting Nehemiah's approval", XL_TAG, SAMPLE))
add("xl-family.html", "Career family at 200% text",
    "On arrival and scrolled. The hero keeps its fixed height up to 130%; beyond that it grows with its text and scrolls away with the page. "
    "Effects stack skill, points and bar. The share and plan bar stays pinned.",
    D.pair(D.family_xl_top, D.family_xl_scrolled, status_on_fill=True), ("Proposed, awaiting Nehemiah's approval", XL_TAG, SAMPLE))
add("xl-planner.html", "Planner at 200% text",
    "On arrival and scrolled. Each score takes its own line; stop cards run full width beside the line; Learning and Done stack; the snackbar wraps.",
    D.pair(D.planner_xl_top, D.planner_xl_scrolled), ("Proposed, awaiting Nehemiah's approval", XL_TAG, SAMPLE))
add("large-screens.html", "Large screens",
    "From 840dp a navigation rail with Matches and Career family side by side; from 600dp the two panes without the rail. Line length stays under 600dp.",
    phone("light", C.tablet("light"), label="Tablet, 1280 x 800, light", cls="tablet")
    + phone("dark", C.tablet("dark"), label="Tablet, 1280 x 800, dark", cls="tablet")
    + phone("light", C.fold("light"), label="Unfolded, 720 x 880, light", cls="fold")
    + phone("dark", C.fold("dark"), label="Unfolded, 720 x 880, dark", cls="fold"),
    ("Proposed, awaiting Nehemiah's approval", SAMPLE))
add("local-character.html", "Local character: two options",
    "A taste call for Nehemiah. Option A borrows from Nairobi's matatu route map: each line carries a route plate, which also names a family without its colour. "
    "Option B keeps the drawing and uses the Kenyan English word stage in the copy. Either, both or neither can ship; the other artboards show neither.",
    phone("light", C.local_a("light"), label="Option A: matatu route plates, light")
    + phone("light", C.local_b("light"), label="Option B: stage in the copy, light")
    + phone("dark", C.local_a("dark"), label="Option A: matatu route plates, dark")
    + phone("dark", C.local_b("dark"), label="Option B: stage in the copy, dark"),
    ("Taste call for Nehemiah (U7)", SAMPLE))


def main(only=None):
    for file, title, intro, boards, tags, notes in ARTBOARDS:
        if only and file not in only:
            continue
        with open(os.path.join(OUT, file), "w", encoding="utf-8", newline="\n") as fh:
            fh.write(page(title, intro, boards, notes, tags))
    md, cbt, summary, worst = contrast.report_md()
    ARTBOARDS.append(("system.html", "System sheet", "", None, (), ""))
    with open(os.path.join(OUT, "system.html"), "w", encoding="utf-8", newline="\n") as fh:
        fh.write(page("System sheet: tokens, lines, shapes, icons, data graphics",
                      "Every colour role in both themes, the six family lines with their stop shapes and icons, depth, and the data graphics. "
                      f"Lowest text contrast {min(summary['Light'][0][0], summary['Dark'][0][0]):.2f}:1, lowest line contrast "
                      f"{min(summary['Light'][1][0], summary['Dark'][1][0]):.2f}:1, closest family pair under simulated colour blindness {worst:.1f} (delta E 1976).",
                      C.system_sheet(None), "", ("Proposed, awaiting Nehemiah's approval",)))
    write_index()
    readme = os.path.join(OUT, "README.md")
    if os.path.exists(readme):
        txt = open(readme, encoding="utf-8").read()
        a, b = "<!-- contrast:start -->", "<!-- contrast:end -->"
        if a in txt:
            pre, rest = txt.split(a, 1)
            post = rest.split(b, 1)[1]
            txt = pre + a + "\n" + cbt + "\n\n" + md + "\n" + b + post
            open(readme, "w", encoding="utf-8", newline="\n").write(txt)
    print(f"wrote {len(ARTBOARDS)} artboards to {OUT}; worst simulated pair {worst:.1f}")


GROUPS = [
    ("Start", ["home-new.html", "home-returning.html", "about.html", "skills-start.html", "skills.html", "interests.html"]),
    ("Results", ["matches.html", "matches-row-open.html", "family-pager.html", "planner.html", "planner-empty.html", "compare.html"]),
    ("Yours", ["journey.html", "profile.html", "privacy.html"]),
    ("Outside the app", ["share-card.html", "widget.html"]),
    ("States", ["empty-matches.html", "empty-journey.html", "error-model.html", "reduced-motion.html"]),
    ("Large text", ["xl-skills.html", "xl-matches.html", "xl-family.html", "xl-planner.html"]),
    ("Layouts and options", ["large-screens.html", "local-character.html", "system.html"]),
]


def write_index():
    meta = {f: (t, i) for f, t, i, *_ in ARTBOARDS}
    meta["system.html"] = ("System sheet", "Tokens, family lines, stop shapes, icons, depth and data graphics, light and dark.")
    body = ""
    for g, files in GROUPS:
        cards = ""
        for f in files:
            t, i = meta[f]
            cards += (f'<a class="gcard" href="{f}"><div class="gthumb"><iframe src="{f}" loading="lazy" tabindex="-1" title="{esc(t)}"></iframe></div>'
                      f'<div class="gtext"><b>{esc(t)}</b><span>{i}</span></div></a>')
        body += f'<h2>{g}</h2><div class="ggrid">{cards}</div>'
    html = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>PathFinder Draft 4, the living map</title>
<link rel="preconnect" href="https://fonts.googleapis.com"><link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link href="https://fonts.googleapis.com/css2?family=DM+Sans:opsz,wght@9..40,400;9..40,500;9..40,600&family=Space+Grotesk:wght@500;700&display=swap" rel="stylesheet">
<style>
body{{margin:0;padding:40px 40px 80px;font-family:'DM Sans',system-ui,sans-serif;background:#F0F9FF;color:#0C4A6E}}
h1{{font-family:'Space Grotesk',sans-serif;font-size:34px;letter-spacing:-.03em;margin:0}}
h2{{font-family:'Space Grotesk',sans-serif;font-size:20px;margin:36px 0 14px}}
p.lead{{max-width:820px;font-size:16px;line-height:1.55;color:#334155}}
.tag{{display:inline-block;font-size:13px;font-weight:600;padding:3px 10px;border-radius:999px;background:#FFF4D6;color:#6B4A00}}
.ggrid{{display:grid;grid-template-columns:repeat(auto-fill,minmax(300px,1fr));gap:20px}}
.gcard{{display:flex;flex-direction:column;background:#fff;border-radius:20px;overflow:hidden;text-decoration:none;color:inherit;
  box-shadow:0 1px 2px rgba(12,74,110,.06),0 6px 16px -6px rgba(12,74,110,.14)}}
.gcard:focus-visible{{outline:3px solid #0369A1;outline-offset:3px}}
.gthumb{{height:230px;overflow:hidden;background:#D9E3EA;position:relative}}
.gthumb iframe{{width:1250px;height:1150px;border:0;transform:scale(.26);transform-origin:0 0;pointer-events:none}}
.gtext{{padding:14px 16px 18px;display:flex;flex-direction:column;gap:6px}}
.gtext b{{font-size:16px}}.gtext span{{font-size:14px;line-height:1.45;color:#475569}}
a.doc{{color:#0369A1;font-weight:600}}
</style></head><body>
<h1>PathFinder Draft 4, the living map</h1>
<p class="lead">Static artboards for review. Each opens light and dark side by side, on a 412 x 915 dp phone frame. Draft 4 grows out of Draft 3:
the route map, Space Grotesk and DM Sans and the blues stay; lines gain identity (a colour and a stop shape per family), depth, family icons and data graphics in the route language.
Tokens, contrast figures, the motion storyboard and accessibility notes are in <a class="doc" href="README.md">README.md</a>.
Yellow notes on the phones are annotations, not part of the design.</p>
<span class="tag">Proposed, awaiting Nehemiah's approval</span>
{body}
</body></html>"""
    with open(os.path.join(OUT, "index.html"), "w", encoding="utf-8", newline="\n") as fh:
        fh.write(html)


if __name__ == "__main__":
    main(sys.argv[1:] or None)
