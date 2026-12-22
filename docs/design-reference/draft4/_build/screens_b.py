"""Draft 4 screens, part B: Career family pager, Planner, Compare, Journey, Profile, Privacy."""
from kit import *
from screens_a import SCORES, RANK, word, match_row, REASONS


def pager_dots(current="data"):
    """Six-stop indicator in the hero: shapes in white on the fill, current filled. Rank order."""
    s = '<svg width="200" height="24" viewBox="0 0 200 24" role="img" aria-label="Family 1 of 6">'
    xs = [14 + i * 34 for i in range(6)]
    s += f'<path d="M{xs[0]} 12H{xs[-1]}" style="stroke:rgba(255,255,255,.35);stroke-width:2"/>'
    for x, k in zip(xs, RANK):
        on = k == current
        s += stop(FAM[k]["shape"], x, 12, 6.5 if on else 5, "#fff", "#fff" if on else "var(--grad-b)", 2.2)
    return s + "</svg>"


def effect_row(skill, pts, key, maxpts=16, negative=False):
    w = abs(pts) / maxpts * 100
    col = f"var(--l-{key})" if not negative else "var(--trunk)"
    words = f"adds about {pts} points" if not negative else f"about {abs(pts)} points toward other families"
    return f"""<div style="padding:10px 0;border-top:1px solid var(--line)" aria-label="{skill}, {words}">
<div class="row"><span class="t-body med">{skill}</span><span class="sp"></span><span class="t-small {"accent semi" if not negative else "muted"}">{"+" if not negative else "-"}{abs(pts)} points</span></div>
<div class="track" style="margin-top:8px;height:6px"><div style="position:absolute;left:0;top:0;bottom:0;width:{w:.0f}%;border-radius:3px;background:{col}"></div></div></div>"""


def family_pager(theme, annotate=True):
    effects = [("Python", 14), ("Pandas", 11), ("SQL", 7)]
    eff = "".join(effect_row(s, p, "data") for s, p in effects)
    neg = effect_row("JavaScript", -4, "data", negative=True)
    a = ""
    if annotate:
        a = ('<div class="annot" style="left:150px;top:96px">Card becomes hero: container transform from the Matches card</div>'
             '<div class="annot right" style="top:250px">Swipe for the next family; shapes show which</div>')
    hero_svg = ('<svg width="412" height="40" viewBox="0 0 412 40" style="position:absolute;left:0;bottom:-20px" aria-hidden="true">'
                + cased("M-10 20 H140 C 170 20, 180 30, 210 30 H430", "var(--l-data)", 6, "var(--bg)") + "</svg>")
    return f"""
<div class="fill" style="position:absolute;left:0;right:0;top:0;height:356px;border-radius:0 0 28px 28px;padding-top:36px">
<div class="pad row" style="margin-left:-6px"><div class="iconbtn onfill" aria-label="Back">{icon("back", 24, "#fff")}</div><span class="sp"></span>
<div class="row gap8" style="height:44px;padding:0 16px;border-radius:22px;background:rgba(255,255,255,.16);color:#fff;font-weight:600;font-size:15px">{icon("bookmark", 20, "#fff")}Save</div></div>
<div class="pad" style="margin-top:6px">{pager_dots()}</div>
<div class="pad" style="margin-top:10px"><p class="t-small" style="color:var(--on-primary-soft)">Your closest match</p>
<div class="row gap8" style="margin-top:4px">{icon("data", 30, "#fff", 2)}<span class="t-hero" style="color:#fff">Data &amp; AI</span></div>
<div class="row gap12" style="margin-top:10px;align-items:flex-end"><span class="t-num" style="font-size:44px;line-height:44px;color:#fff">44%</span>
<span class="t-small" style="color:var(--on-primary-soft);padding-bottom:4px">Resemblance to developers in this family. Partial.</span></div>
<p class="t-small" style="margin-top:12px;color:var(--on-primary-muted)">Collect, clean and store data, look for patterns, build models that predict.</p></div>
{hero_svg}</div>
{a}
<div class="pad" style="position:absolute;top:384px;left:0;right:0">
<div class="row"><span class="t-section">Why it fits you</span><span class="sp"></span><span class="t-cap muted">With today's model</span></div>
<div style="margin-top:6px">{eff}</div>
<p class="t-small semi muted" style="margin-top:12px">Pulling you elsewhere</p>
<div>{neg}</div>
<div class="softbox row gap12" style="margin-top:14px;padding:12px 14px">{fstop_svg("data")}<div><p class="t-small"><span class="semi">71% of developers in this family use Pandas.</span></p>
<p class="t-cap muted">Of 2,665 Data &amp; AI developers, Stack Overflow 2024 survey.</p></div></div>
</div>
<div style="position:absolute;left:0;right:0;bottom:0;padding:14px 24px 34px;background:var(--surface);box-shadow:0 -1px 0 var(--line);z-index:8" class="row gap12">
<div class="iconbtn" style="box-shadow:inset 0 0 0 1.5px var(--outline);border-radius:16px;width:56px;height:56px;color:var(--accent)" aria-label="Share summary">{icon("share")}</div>
<div class="btn primary" style="flex:1">{icon("route", 22, "#fff")}Plan this route</div></div>"""


def fstop_svg(key, r=8):
    return f'<svg width="28" height="28" viewBox="0 0 28 28" aria-hidden="true">{fstop(key, 14, 14, r, True, 2.5)}</svg>'


# ---------------------------------------------------------------------------
# Planner
# ---------------------------------------------------------------------------
def plan_stop(name, gain, share, demand, note, state, y):
    tgl = ""
    for lab in ["Learning", "Done"]:
        on = lab == state
        tgl += (f'<div style="height:40px;padding:0 14px;border-radius:12px;display:flex;align-items:center;gap:6px;font-size:14px;font-weight:600;'
                f'{"background:var(--primary);color:#fff" if on else "color:var(--ink);box-shadow:inset 0 0 0 1.5px var(--outline)"}">'
                f'{icon("check", 16, "#fff", 2.6) if on else ""}{lab}</div>')
    return f"""<div class="card" style="position:absolute;left:66px;right:20px;top:{y}px;padding:14px 16px">
<div class="row"><span class="t-body semi">{name}</span><span class="sp"></span><span class="t-small accent semi">about +{gain} points</span></div>
<p class="t-cap muted" style="margin-top:2px">{note}</p>
<p class="t-cap" style="margin-top:6px">{share}</p>
{'<p class="t-cap accent semi">In demand in US job ads</p>' if demand else ''}
<div class="row gap8" style="margin-top:10px">{tgl}<span class="sp"></span><span class="row gap4 t-small accent semi" style="height:40px" aria-label="Open a free guide, opens your browser">Guide{icon("external", 16)}</span></div></div>"""


def planner(theme, annotate=True):
    stops = [("Scikit-Learn", 9, "58% of Data & AI developers use it", True, "Trains and checks machine learning models in Python", "Done", 246),
             ("Torch/PyTorch", 7, "41% of Data & AI developers use it", False, "Used to build and train deep learning models", "Learning", 436),
             ("Apache Spark", 5, "22% of Data & AI developers use it", False, "Processes data too big for one computer", None, 626)]
    svg = glow_defs()
    svg += you(36, 214, 8, False)
    svg += cased("M36 222 V780", "var(--l-data)", 5)
    for i, (_, _, _, _, _, st, y) in enumerate(stops):
        yy = y + 26
        svg += fstop("data", 36, yy, 8, filled=(st == "Done"), sw=3)
        if st == "Done":
            svg += f'<path d="M31.5 {yy}l3 3 6-6" style="fill:none;stroke:var(--surface);stroke-width:2.4" stroke-linecap="round" stroke-linejoin="round"/>'
    svg += fstop("data", 36, 796, 13, True, 3, glow=True)
    cards = "".join(plan_stop(n, g, sh, d, no, st, y) for n, g, sh, d, no, st, y in stops)
    a = ('<div class="annot right" style="top:96px">Score rolls as stops are toggled (the years odometer, reused)</div>' if annotate else "")
    return f"""
<div class="pad row" style="margin-left:-12px;padding-top:2px"><div class="iconbtn" aria-label="Back">{icon("back")}</div><span class="t-small muted">Plan your route</span></div>
<div class="pad"><div class="t-display">To Data &amp; AI</div>
<div class="row gap8" style="margin-top:6px;align-items:baseline"><span class="t-num" style="font-size:22px">44%</span><span class="t-small muted">now</span>
<span class="t-num accent" style="font-size:22px;margin-left:12px">57%</span><span class="t-small muted">with every stop below</span></div>
<p class="t-cap muted" style="margin-top:4px">Points show how much closer your skills would be to developers in this family. They are not job odds.</p></div>
{a}
<svg width="412" height="915" viewBox="0 0 412 915" style="position:absolute;left:0;top:0" aria-hidden="true">{svg}</svg>
<div style="position:absolute;left:58px;top:204px" class="t-small semi">You, with 8 skills</div>
{cards}
<div style="position:absolute;left:66px;right:20px;top:784px" class="row"><span class="t-body semi">Data &amp; AI</span><span class="sp"></span><span class="t-small muted">and 2 more stops</span></div>
<div class="snack" style="bottom:36px">Scikit-Learn added to your answers<b>Update my matches</b></div>"""


def planner_empty(theme):
    svg = glow_defs() + you(36, 186, 8, False) + cased("M36 194 V330", "var(--l-data)", 5) + fstop("data", 36, 344, 13, True, 3, glow=True)
    return f"""
<div class="pad row" style="margin-left:-12px;padding-top:2px"><div class="iconbtn" aria-label="Back">{icon("back")}</div><span class="t-small muted">Plan your route</span></div>
<div class="pad"><div class="t-display">To Data &amp; AI</div>
<div class="row gap8" style="margin-top:6px;align-items:baseline"><span class="t-num" style="font-size:22px">81%</span><span class="t-small muted">now</span></div></div>
<svg width="412" height="400" viewBox="0 0 412 400" style="position:absolute;left:0;top:0" aria-hidden="true">{svg}</svg>
<div style="position:absolute;left:66px;right:24px;top:176px" class="t-small semi">You, with 19 skills</div>
<div style="position:absolute;left:66px;right:24px;top:220px"><div class="t-title balance">You already have the skills that matter most here</div>
<p class="t-body muted" style="margin-top:8px">No single skill would move this score by more than a point. Compare with another family to see where new skills would count.</p></div>
<div style="position:absolute;left:66px;right:24px;top:334px" class="t-body semi">Data &amp; AI</div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:36px;display:flex;flex-direction:column;gap:12px">
<div class="btn secondary">{icon("compare", 20)}Compare with another family</div><div class="btn primary">Back to Data &amp; AI</div></div>"""


# ---------------------------------------------------------------------------
# Compare
# ---------------------------------------------------------------------------
def compare(theme, annotate=True):
    cx = 206
    svg = glow_defs()
    # shared stretch as a double line, then each branch on its own
    svg += cased(f"M{cx - 4} 200 V330", "var(--l-data)", 5)
    svg += f'<path d="M{cx + 4} 200 V330" style="fill:none;stroke:var(--l-web);stroke-width:5" stroke-linecap="round"/>'
    svg += cased(f"M{cx - 4} 330 C {cx - 4} 380, 96 370, 96 420 V560", "var(--l-data)", 5)
    svg += cased(f"M{cx + 4} 330 C {cx + 4} 380, 316 370, 316 420 V560", "var(--l-web)", 5)
    svg += you(cx, 192, 9, False)
    for y in (240, 286):
        svg += f'<circle cx="{cx}" cy="{y}" r="7" style="fill:var(--surface);stroke:var(--ink);stroke-width:2.5"/>'
    for y in (450, 500):
        svg += fstop("data", 96, y, 6.5, False, 2.6) + fstop("web", 316, y, 6.5, False, 2.6)
    svg += fstop("data", 96, 580, 13, True, 3, glow=True) + fstop("web", 316, 580, 12, True, 3, glow=True)

    def lbl(x, y, t, anchor="start", cls=""):
        return f'<div class="t-small {cls}" style="position:absolute;top:{y - 10}px;{"left:" + str(x) + "px" if anchor == "start" else "right:" + str(412 - x) + "px;text-align:right"}">{t}</div>'
    labels = (lbl(222, 240, "Python <span class='muted'>helps both</span>") + lbl(222, 286, "SQL <span class='muted'>helps both</span>")
              + lbl(112, 450, "Pandas <span class='accent semi'>+11</span>") + lbl(112, 500, "NumPy <span class='accent semi'>+5</span>")
              + lbl(300, 450, "<span class='accent semi'>+8</span> TypeScript", "end") + lbl(300, 500, "<span class='accent semi'>+6</span> React", "end"))
    ends = (f'<div style="position:absolute;left:24px;top:606px;width:150px"><div class="t-num" style="font-size:28px">44%</div><div class="t-small semi">Data &amp; AI</div></div>'
            f'<div style="position:absolute;right:24px;top:606px;width:170px;text-align:right"><div class="t-num" style="font-size:28px">38%</div><div class="t-small semi">Web development</div></div>')
    a = ('<div class="annot" style="left:230px;top:330px">Shared stretch: a double line in both colours</div>' if annotate else "")
    return f"""
<div class="pad row" style="margin-left:-12px;padding-top:2px"><div class="iconbtn" aria-label="Back">{icon("back")}</div><span class="t-small muted">Compare</span></div>
<div class="pad"><div class="t-display">Data &amp; AI and Web development</div>
<p class="t-small muted" style="margin-top:6px">Gains show how many points a skill would add to each score.</p></div>
<svg width="412" height="915" viewBox="0 0 412 915" style="position:absolute;left:0;top:0" aria-hidden="true">{svg}</svg>
{labels}{ends}{a}
<div class="pad" style="position:absolute;left:0;right:0;top:690px">
<div class="softbox" style="padding:12px 14px"><p class="t-small"><span class="semi">Shared:</span> Python and SQL count toward both.</p>
<p class="t-small" style="margin-top:4px"><span class="semi">Only Data &amp; AI:</span> Pandas, NumPy, Jupyter.</p>
<p class="t-small" style="margin-top:4px"><span class="semi">Only Web development:</span> JavaScript, TypeScript, React.</p></div>
<div class="btn secondary" style="margin-top:12px;height:48px">Change the second family</div></div>"""


# ---------------------------------------------------------------------------
# Journey (Saved, grown up)
# ---------------------------------------------------------------------------
HIST = {  # seven runs, oldest first; sample data
    "data": [30, 33, 31, 36, 40, 41, 44], "web": [52, 48, 47, 44, 40, 40, 38], "systems": [8, 8, 9, 8, 8, 7, 7],
    "devops": [5, 6, 7, 6, 6, 6, 6], "mobile": [3, 3, 4, 4, 4, 4, 3], "game": [2, 2, 2, 2, 2, 2, 2]}


def journey_chart(w=364, h=200, highlight=5):
    pad_l, pad_r, pad_t, pad_b = 8, 92, 12, 26
    iw, ih = w - pad_l - pad_r, h - pad_t - pad_b
    n = 7
    X = lambda i: pad_l + iw * i / (n - 1)
    Y = lambda v: pad_t + ih * (1 - v / 60)
    s = glow_defs()
    for v in (0, 20, 40, 60):
        s += f'<path d="M{pad_l} {Y(v):.1f}H{pad_l + iw}" style="stroke:var(--line);stroke-width:1"/>'
        if v:
            s += f'<text x="{pad_l}" y="{Y(v) - 4:.1f}" style="font:500 11px DM Sans,system-ui,sans-serif;fill:var(--muted)">{v}%</text>'
    s += f'<path d="M{X(highlight):.1f} {pad_t}V{pad_t + ih}" style="stroke:var(--accent);stroke-width:1.5;stroke-dasharray:3 3"/>'
    for k in ["game", "mobile", "devops", "systems", "web", "data"]:
        pts = " ".join(f"{X(i):.1f},{Y(v):.1f}" for i, v in enumerate(HIST[k]))
        wdt = 3.5 if k in ("data", "web") else 2
        s += f'<polyline points="{pts}" style="fill:none;stroke:var(--casing);stroke-width:{wdt + 3}" stroke-linejoin="round" stroke-linecap="round"/>'
        s += f'<polyline points="{pts}" style="fill:none;stroke:var(--l-{k});stroke-width:{wdt}" stroke-linejoin="round" stroke-linecap="round"/>'
        s += fstop(k, round(X(6), 1), round(Y(HIST[k][-1]), 1), 5.5 if k in ("data", "web") else 3.8, k == "data", 2.4, glow=(k == "data"))
    s += f'<text x="{X(6) + 12:.0f}" y="{Y(44) + 4:.0f}" style="font:600 12px DM Sans,system-ui,sans-serif;fill:var(--ink)">Data &amp; AI</text>'
    s += f'<text x="{X(6) + 12:.0f}" y="{Y(38) + 8:.0f}" style="font:600 12px DM Sans,system-ui,sans-serif;fill:var(--ink)">Web</text>'
    s += f'<text x="{X(6) + 12:.0f}" y="{Y(5) + 2:.0f}" style="font:500 11px DM Sans,system-ui,sans-serif;fill:var(--muted)">Four others</text>'
    s += f'<text x="{X(6) + 12:.0f}" y="{Y(5) + 15:.0f}" style="font:500 11px DM Sans,system-ui,sans-serif;fill:var(--muted)">under 10%</text>'
    for i, d in [(0, "2 Oct"), (3, "8 Nov"), (6, "19 Dec")]:
        s += f'<text x="{X(i):.1f}" y="{h - 6}" text-anchor="{"start" if i == 0 else "middle" if i < 6 else "end"}" style="font:500 11px DM Sans,system-ui,sans-serif;fill:var(--muted)">{d}</text>'
    return f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="Across 7 runs, Data and AI rose from 30% to 44%">{s}</svg>'


def saved_row(k, p, change):
    return f"""<div class="row gap12" style="padding:12px 0;border-top:1px solid var(--line)">
<div style="width:44px;height:44px;border-radius:14px;background:var(--soft);display:flex;align-items:center;justify-content:center">{fam_icon(k, 24)}</div>
<div style="flex:1"><div class="t-body med">{FAM[k]["name"]}</div><div class="t-small">{p}% on your latest run</div><div class="t-cap muted">{change}</div></div>
<div class="iconbtn" aria-label="More options for {FAM[k]['name']}" style="color:var(--muted)"><svg width="20" height="20" viewBox="0 0 20 20" fill="currentColor"><circle cx="10" cy="4" r="1.8"/><circle cx="10" cy="10" r="1.8"/><circle cx="10" cy="16" r="1.8"/></svg></div></div>"""


def journey(theme, annotate=True):
    a = ('<div class="annot right" style="top:166px">Tap a run to highlight it; the timeline scrolls to it</div>'
         '<div class="annot right" style="top:420px">Replay moves the stops through the runs, REPLAY_STEP each</div>') if annotate else ""
    return f"""
<div class="pad" style="padding-top:8px"><div class="t-display">Your journey</div></div>
<div class="card" style="margin:14px 24px 0;padding:16px 12px 10px 16px">
<div class="row"><span class="t-section">How your matches moved</span><span class="sp"></span>
<span class="row gap4 t-small accent semi" style="height:40px">{icon("play", 18)}Replay</span></div>
<div style="margin-top:4px">{journey_chart(340, 196)}</div>
<p class="t-small" style="margin-top:8px">Across 7 runs, Data &amp; AI rose from 30% to 44%.</p></div>
{a}
<div class="pad" style="margin-top:20px"><div class="row"><span class="t-section">Saved families</span></div>
<div style="margin-top:6px">{saved_row("data", 44, "Up 6 points since you saved it")}{saved_row("web", 38, "Down 4 points since you saved it")}</div></div>
<div class="pad" style="margin-top:14px"><span class="t-section">Runs</span>
<div class="card row gap12" style="margin-top:10px;padding:12px 14px"><div style="flex:1"><div class="t-small semi">19 Dec 2026, 8 skills</div><div class="t-small">Data &amp; AI, 44%</div><div class="t-cap accent">Up 3 points</div></div>{icon("chev", 20)}</div></div>
{bnav("Journey")}"""


# ---------------------------------------------------------------------------
# Profile and Privacy
# ---------------------------------------------------------------------------
def answer_row(label, value, first=False):
    return f"""<div class="row" style="min-height:60px;padding:8px 0;{"" if first else "border-top:1px solid var(--line);"}">
<div style="flex:1"><div class="t-cap muted">{label}</div><div class="t-body">{value}</div></div><span class="t-small accent semi">Change</span></div>"""


def profile(theme):
    chips = "".join(f'<span class="chip green" style="height:34px;margin:3px 0">{icon("check", 14, "currentColor", 2.6)}{s}</span>'
                    for s in ["Python", "SQL", "Pandas", "Git", "PostgreSQL", "NumPy", "JavaScript", "Docker"])
    wants = "".join(f'<span class="chip soft" style="height:34px;margin:3px 0">{icon("flag", 14, "currentColor", 2.2)}{s}</span>' for s in ["Torch/PyTorch", "Scikit-Learn"])
    return f"""
<div class="pad" style="padding-top:8px"><div class="t-display">Your profile</div><p class="t-body muted" style="margin-top:4px">PathFinder matches you on these answers.</p></div>
<div class="card" style="margin:14px 24px 0;padding:6px 16px 12px">
{answer_row("Education", "Bachelor's degree", True)}{answer_row("Years of coding", "2 years")}
<div style="border-top:1px solid var(--line);padding-top:10px"><div class="row"><span class="t-cap muted">Skills</span><span class="sp"></span><span class="t-small accent semi">Change</span></div>
<div class="chips" style="margin-top:4px">{chips}</div><p class="t-cap muted" style="margin-top:4px">3 languages, 1 database, 2 tools and 2 frameworks</p></div>
<div style="border-top:1px solid var(--line);padding-top:10px;margin-top:10px"><div class="row"><span class="t-cap muted">Want to work with</span><span class="sp"></span><span class="t-small accent semi">Change</span></div>
<div class="chips" style="margin-top:4px">{wants}</div></div></div>
<div class="pad row gap12" style="margin-top:16px;align-items:flex-start">{icon("check", 22, "var(--green-icon)", 2.6)}<div><div class="t-body semi">Your matches use these answers</div><div class="t-small muted">Matched on 19 Dec 2026</div></div></div>
<div class="card row gap12" style="margin:16px 24px 0;padding:0 16px;height:64px">{icon("lock", 22, "var(--accent)")}<div style="flex:1"><div class="t-body med">Privacy and your data</div><div class="t-cap muted">Everything stays on this phone</div></div>{icon("chev", 20, "var(--muted)")}</div>
<div class="pad" style="margin-top:18px"><span class="t-section">About PathFinder</span>
<p class="t-small muted" style="margin-top:6px">Compared with 120,450 developer profiles</p></div>
{bnav("Profile")}"""


def privacy(theme):
    def li(ic, t, sub):
        return (f'<div class="row gap12" style="padding:10px 0;align-items:flex-start">{icon(ic, 22, "var(--accent)")}'
                f'<div><div class="t-body med">{t}</div><div class="t-small muted">{sub}</div></div></div>')
    return f"""
<div class="pad row" style="margin-left:-12px;padding-top:2px"><div class="iconbtn" aria-label="Back">{icon("back")}</div></div>
<div class="pad"><div class="t-display">Privacy and your data</div>
<p class="t-body muted" style="margin-top:8px">PathFinder works out your matches on this phone. It has no account, and nothing you enter is sent anywhere.</p></div>
<div class="card" style="margin:16px 24px 0;padding:6px 16px">
<p class="t-small semi" style="padding-top:10px">Kept on this phone only</p>
{li("person", "Your answers", "Education, years of coding, skills and wants")}
{li("journey", "Your runs and saved families", "So your journey works offline")}
{li("route", "Your plans and feedback", "Stops you are learning and answers you gave")}</div>
<div class="card" style="margin:12px 24px 0;padding:6px 16px">
<p class="t-small semi" style="padding-top:10px">Never collected</p>
<p class="t-small muted" style="padding:6px 0 12px">Your name, contact details, location, contacts or anything else on your phone.</p></div>
<div class="pad" style="margin-top:12px"><p class="t-small muted">Guides in the planner open in your browser, which follows its own privacy policy.</p></div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:36px">
<div class="btn danger">{icon("trash", 20)}Delete all my data</div>
<p class="t-cap muted" style="text-align:center;margin-top:10px">Removes your answers, runs, saved families and plans from this phone. This can't be undone.</p></div>"""
