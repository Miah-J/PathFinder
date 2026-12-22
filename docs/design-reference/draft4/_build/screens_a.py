"""Draft 4 screens, part A: Home, About you, Skills, Interests, Matches."""
from kit import *

# Sample run used across the artboards (sums to 100, like predict_proba). Sample data, not model output.
SCORES = {"data": 44, "web": 38, "systems": 7, "devops": 6, "mobile": 3, "game": 2}
RANK = sorted(SCORES, key=lambda k: -SCORES[k])
ALPHA = ["data", "devops", "game", "mobile", "systems", "web"]


def word(p):
    """Placeholder resemblance words until calibration.json version 2 fixes the bands."""
    if p >= 60:
        return "Strong resemblance"
    if p >= 25:
        return "Partial resemblance"
    if p >= 10:
        return "Slight resemblance"
    return "Little overlap yet"


def logo(size=40):
    return (f'<div style="width:{size}px;height:{size}px;border-radius:{size * .3:.0f}px;background:linear-gradient(150deg,var(--grad-a),var(--grad-b));'
            f'display:flex;align-items:center;justify-content:center;color:#fff">{icon("route", size * .6, "#fff", 2.4)}</div>')


# ---------------------------------------------------------------------------
# Home map (new and returning)
# ---------------------------------------------------------------------------
def home_map(theme, scores=None, pulse=False, w=364, h=286, plates=False):
    ys = [38 + i * 42 for i in range(6)]
    cy = 143
    x0, xb, xe = 52, 112, (172 if scores else 214)
    svg = glow_defs()
    # ghost lines in the grid colour, clear of the routes
    svg += f'<path d="M-10 18 C 90 18, 140 -4, 250 -4" style="fill:none;stroke:var(--grid);stroke-width:10"/>'
    svg += f'<path d="M120 {h + 8} C 200 {h - 14}, 260 {h - 6}, {w + 10} {h - 22}" style="fill:none;stroke:var(--grid);stroke-width:10"/>'
    order = sorted(range(6), key=lambda i: abs(ys[i] - cy), reverse=True)
    lead = max(scores, key=scores.get) if scores else None
    for i in order:
        k = ALPHA[i]
        y = ys[i]
        if scores:
            p = scores[k]
            wdt = 2.5 + 5 * (p / 50) ** 0.8
        else:
            wdt = 4
        d = f"M{x0} {cy} H{xb - 30} C {xb + 6} {cy}, {xb - 6} {y}, {xb + (24 if scores else 40)} {y} H{xe}"
        svg += cased(d, f"var(--l-{k})", round(min(wdt, 8), 1))
    for i in range(6):
        k = ALPHA[i]
        y = ys[i]
        if scores:
            p = scores[k]
            r = 5 + 8 * (p / 50) ** 0.7
            svg += fstop(k, xe, y, round(min(r, 12), 1), filled=(k == lead), sw=3, glow=(k == lead))
        else:
            svg += fstop(k, xe, y, 7, False, 3)
        name = FAM[k]["name"]
        svg += f'<text x="{xe + (18 if scores else 20)}" y="{y + 5}" style="font:500 {13 if scores else 14}px DM Sans,system-ui,sans-serif;fill:var(--ink)">{esc(name)}</text>'
        if scores:
            svg += f'<text x="{w - 6}" y="{y + 5}" text-anchor="end" style="font:700 14px Space Grotesk,system-ui,sans-serif;fill:var(--muted);font-variant-numeric:tabular-nums">{scores[k]}%</text>'
        if plates:
            ab = {"data": "DA", "devops": "DC", "game": "GG", "mobile": "MD", "systems": "SE", "web": "WD"}[k]
            svg += (f'<rect x="{xb + 16}" y="{y - 10}" width="28" height="20" rx="5" style="fill:var(--l-{k})"/>'
                    f'<text x="{xb + 30}" y="{y + 4.5}" text-anchor="middle" style="font:700 11px Space Grotesk,system-ui,sans-serif;fill:{"#fff" if theme == "light" else "#081620"}">{ab}</text>')
    if pulse:
        svg += ('<circle cx="140" cy="56" r="12" style="fill:url(#glow-data)"/><circle cx="140" cy="56" r="3.5" style="fill:var(--l-data)"/>'
                '<circle cx="152" cy="206" r="12" style="fill:url(#glow-mobile)"/><circle cx="152" cy="206" r="3.5" style="fill:var(--l-mobile)"/>')
    svg += you(x0 - 14, cy, 9, True, 26)
    return f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="Six routes leading from you, one to each tech career family">{svg}</svg>'


def how_it_works():
    s = '<svg width="364" height="64" viewBox="0 0 364 64">'
    xs = [54, 182, 310]
    s += f'<path d="M{xs[0]} 18H{xs[2]}" style="stroke:var(--route-light);stroke-width:3"/>'
    for i, x in enumerate(xs):
        if i == 0:
            s += f'<circle cx="{x}" cy="18" r="16" style="fill:var(--primary)"/><text x="{x}" y="23" text-anchor="middle" style="font:600 14px DM Sans,system-ui,sans-serif;fill:#fff">1</text>'
        else:
            s += f'<circle cx="{x}" cy="18" r="15" style="fill:var(--surface);stroke:var(--accent);stroke-width:2.5"/><text x="{x}" y="23" text-anchor="middle" style="font:600 14px DM Sans,system-ui,sans-serif;fill:var(--accent)">{i + 1}</text>'
    for x, t in zip(xs, ["Your background", "Your skills", "Your routes"]):
        s += f'<text x="{x}" y="56" text-anchor="middle" style="font:500 14px DM Sans,system-ui,sans-serif;fill:var(--ink)">{t}</text>'
    return s + "</svg>"


def home_new(theme, annotate=True, pulse=True):
    a = ('<div class="annot" style="left:150px;top:300px">FLOW: one slow pulse runs along each line, twice, then rests</div>'
         if annotate else "")
    return f"""
<div class="pad row gap12" style="height:64px">{logo()}<span class="t-title">PathFinder</span></div>
<div class="card" style="margin:0 24px;border-radius:28px;padding:4px 0 4px 0;display:flex;justify-content:center">{home_map(theme, pulse=pulse)}</div>
{a}
<div class="pad" style="margin-top:26px"><div class="t-hero">Where could your skills take you?</div>
<p class="t-body muted" style="margin-top:12px">Tell PathFinder what you've worked with. It compares you with working developers and maps the tech careers you're closest to.</p></div>
<div style="margin:22px 24px 0">{how_it_works()}</div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:40px"><div class="btn primary">Build my profile</div>
<p class="t-cap muted" style="text-align:center;margin-top:12px">Takes about a minute. Your answers never leave this phone.</p></div>"""


def home_returning(theme, annotate=True):
    a = ('<div class="annot" style="left:150px;top:96px">Stops and lines sized by your latest run; the closest line glows</div>' if annotate else "")
    return f"""
<div class="pad row gap12" style="height:64px">{logo()}<span class="t-title">PathFinder</span><span class="sp"></span>
<div class="iconbtn" aria-label="Privacy and your data">{icon("lock", 22)}</div></div>
<div class="card" style="margin:0 24px;border-radius:28px;padding:4px 0;display:flex;justify-content:center">{home_map(theme, SCORES)}</div>
{a}
<div class="pad" style="margin-top:26px">
<p class="t-small muted">Your map, from 19 Dec 2026</p>
<div class="t-display" style="margin-top:6px">Your closest route is Data &amp; AI</div>
<p class="t-body muted" style="margin-top:10px">Close call with Web development. Based on 8 skills, a bachelor's degree and 2 years of coding.</p></div>
<div class="softbox row gap12" style="margin:18px 24px 0;padding:12px 14px">{icon("journey", 22, "var(--accent)")}<div style="flex:1"><p class="t-small semi">Data &amp; AI is up 14 points since your first run</p><p class="t-cap muted">Seven runs since 2 Oct. Open your journey.</p></div>{icon("chev", 20, "var(--muted)")}</div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:40px;display:flex;flex-direction:column;gap:12px">
<div class="btn primary">See my matches</div><div class="btn secondary">Update my skills</div></div>"""


# ---------------------------------------------------------------------------
# About you
# ---------------------------------------------------------------------------
def about(theme):
    eds = ["Secondary school", "At university, no degree yet", "Diploma or associate degree", "Bachelor's degree",
           "Master's degree or higher", "Something else"]
    rows = ""
    for i, e in enumerate(eds):
        on = i == 3
        radio = (f'<svg width="22" height="22" viewBox="0 0 22 22"><circle cx="11" cy="11" r="10" style="fill:var(--primary)"/>'
                 f'<path d="m6.5 11.3 3 3 6-6.3" style="fill:none;stroke:#fff;stroke-width:2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>' if on else
                 '<svg width="22" height="22" viewBox="0 0 22 22"><circle cx="11" cy="11" r="9.5" style="fill:none;stroke:var(--outline);stroke-width:2"/></svg>')
        rows += (f'<div class="row gap12" style="height:52px;padding:0 16px;{"background:var(--soft);" if on else ""}'
                 f'{"border-top:1px solid var(--line);" if i else ""}">{radio}<span class="t-body {"semi" if on else ""}">{e}</span></div>')
    picks = "".join(f'<div style="flex:1;height:48px;border-radius:12px;display:flex;align-items:center;justify-content:center;font-weight:600;'
                    f'{"background:var(--primary);color:#fff" if p == "2" else "background:var(--surface);color:var(--ink);box-shadow:inset 0 0 0 1.5px var(--outline)"}">{p}</div>'
                    for p in ["0", "1", "2", "3", "5", "10+"])
    return f"""
{step_header(1, 4, "Start with where you are now")}
<div class="pad" style="margin-top:18px"><p class="t-small semi muted" style="margin-bottom:8px">Highest education</p>
<div style="background:var(--surface);border-radius:20px;overflow:hidden;box-shadow:inset 0 0 0 1.5px var(--outline)">{rows}</div></div>
<div class="pad" style="margin-top:22px"><p class="t-small semi muted">Years spent coding</p>
<div class="row" style="margin-top:6px"><div class="iconbtn" style="box-shadow:inset 0 0 0 1.5px var(--outline);border-radius:16px;width:56px;height:56px;color:var(--accent)" aria-label="One year fewer">{icon("minus")}</div>
<div class="sp" style="text-align:center"><span class="t-num" style="font-size:40px">2</span> <span class="t-body muted">years</span></div>
<div class="iconbtn" style="box-shadow:inset 0 0 0 1.5px var(--outline);border-radius:16px;width:56px;height:56px;color:var(--accent)" aria-label="One year more">{icon("plus")}</div></div>
<div class="row gap8" style="margin-top:12px">{picks}</div>
<p class="t-cap muted" style="margin-top:10px">Include school, bootcamps and teaching yourself. Starting out? Zero is fine.</p></div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:36px"><div class="btn primary">Continue</div></div>"""


# ---------------------------------------------------------------------------
# Skills with the live strip and suggestions
# ---------------------------------------------------------------------------
def live_strip(scores=None, compact=False):
    """Six stops on one line. Sizes follow live scores from 3 picks; no numbers."""
    w = 364
    xs = [30 + i * 60.8 for i in range(6)]
    s = f'<svg width="{w}" height="62" viewBox="0 0 {w} 62" role="img" aria-label="Closest so far: Data and AI">{glow_defs()}'
    s += f'<path d="M{xs[0]} 22H{xs[-1]}" style="stroke:var(--trunk);stroke-width:2;stroke-dasharray:1 5" stroke-linecap="round"/>'
    lead = max(scores, key=scores.get) if scores else None
    for x, k in zip(xs, ALPHA):
        if scores:
            r = 4.5 + 8.5 * (scores[k] / 50) ** 0.75
            s += fstop(k, x, 22, round(min(r, 12.5), 1), filled=(k == lead), sw=2.8, glow=(k == lead))
        else:
            s += fstop(k, x, 22, 7, False, 2.8)
        s += f'<text x="{x}" y="56" text-anchor="middle" style="font:{"600" if k == lead else "500"} 12px DM Sans,system-ui,sans-serif;fill:{"var(--ink)" if k == lead else "var(--muted)"}">{FAM[k]["short"]}</text>'
    return s + "</svg>"


LIVE = {"data": 40, "web": 30, "systems": 12, "devops": 10, "mobile": 5, "game": 3}


def skills(theme, picks_n=8):
    started = picks_n >= 3
    tray_items = ["Python", "SQL", "Pandas", "Git", "PostgreSQL", "NumPy", "Docker", "JavaScript"][:picks_n]
    lang = [("Python", True), ("SQL", True), ("JavaScript", True), ("HTML/CSS", False), ("TypeScript", False), ("Java", False),
            ("Bash/Shell", False), ("C#", False), ("C++", False), ("PHP", False), ("Go", False), ("Kotlin", False), ("R", False)]
    if not started:
        lang = [(n, n in tray_items) for n, _ in lang]
    chips = "".join(f'<span class="chip{" on" if on else ""}">{icon("check" if on else "plus", 16, "currentColor", 2.4)}{esc(n)}</span>' for n, on in lang)
    sugg = ["Pandas", "NumPy", "Jupyter", "Matplotlib", "Scikit-Learn"] if started else []
    sugg_html = ("".join(f'<span class="chip soft" style="margin:0">{icon("plus", 16, "currentColor", 2.4)}{s}</span>' for s in sugg))
    sugg_block = (f'<div class="pad" style="margin-top:12px;height:76px"><p class="t-small"><span class="semi">Often used with Python.</span> <span class="muted">Have you used any of these?</span></p>'
                  f'<div class="row gap8" style="margin-top:8px;overflow:hidden;white-space:nowrap">{sugg_html}</div></div>') if started else \
        ('<div class="pad" style="margin-top:12px;height:76px"><p class="t-small muted">Suggestions appear here once you pick a skill.</p></div>')
    tray = ("".join(f'<span class="chip on" style="height:36px;margin:0">{t}{icon("close", 14, "currentColor", 2.4)}</span>' for t in tray_items)
            if tray_items else '<span class="t-small muted">Your picks will appear here</span>')
    if started:
        hint = f'<p class="t-small"><span class="semi">Closest so far: Data &amp; AI.</span> <span class="muted">{picks_n} skills. Matches at this size were right about 6 times in 10 in testing. More skills sharpen it.</span></p>'
    else:
        left = 3 - picks_n
        hint = f'<p class="t-small muted">Pick {left} more and the map starts to move.</p>'
    btn = '<div class="btn primary">Continue</div>' if started else '<div class="btn disabled">Continue</div>'
    a = ('<div class="annot" style="right:10px;bottom:236px">LIVE spring: stops resize as you pick; no numbers here</div>'
         '<div class="annot" style="right:10px;top:330px">Changes by cross-fade, never while you scroll</div>') if started else ""
    return f"""
<div class="pad" style="padding-top:4px"><div class="row" style="margin-left:-12px"><div class="iconbtn">{icon("back")}</div>
<span class="t-small muted" style="margin-left:auto">Step 2 of 4</span></div>
<div class="t-display" style="margin-top:6px">What have you worked with?</div></div>
<div class="pad" style="margin-top:14px"><div class="search">{icon("search", 22)}Search, for example js or k8s</div></div>
<div class="pad" style="margin-top:12px"><div class="seg"><div class="on">Languages<small>{min(picks_n, 3)} picked</small></div><div>Databases<small>{"1 picked" if started else "None yet"}</small></div><div>Tools<small>{"2 picked" if started else "None yet"}</small></div><div>Frameworks<small>{"2 picked" if started else "None yet"}</small></div></div></div>
{sugg_block}
<div class="pad" style="margin-top:4px"><div class="chips">{chips}</div></div>
{a}
<div style="position:absolute;left:0;right:0;bottom:0;background:var(--surface);border-radius:24px 24px 0 0;padding:14px 24px 34px;box-shadow:0 -10px 24px -14px rgba(12,74,110,.35);z-index:8" class="{"" if theme == "light" else ""}">
<div class="row gap8" style="height:40px;overflow:hidden;white-space:nowrap">{tray}</div>
<div style="margin-top:8px">{live_strip(LIVE if started else None)}</div>
<div style="margin-top:2px;min-height:40px">{hint}</div>
<div style="margin-top:10px">{btn}</div></div>"""


# ---------------------------------------------------------------------------
# Interests
# ---------------------------------------------------------------------------
def interests(theme):
    keep = [("Python", True), ("SQL", True), ("Pandas", True), ("Git", True), ("PostgreSQL", True), ("NumPy", True), ("Docker", False), ("JavaScript", True)]
    keep_html = "".join(
        (f'<span class="chip green">{icon("check", 16, "currentColor", 2.4)}{n}</span>' if on else
         f'<span class="chip">{icon("plus", 16, "currentColor", 2.4)}{n}</span>') for n, on in keep)
    want = [("Torch/PyTorch", True), ("Scikit-Learn", True), ("Apache Spark", False), ("TensorFlow", False), ("Kubernetes", False), ("React", False), ("Rust", False)]
    want_html = "".join(f'<span class="chip{" on" if on else ""}">{icon("check" if on else "plus", 16, "currentColor", 2.4)}{n}</span>' for n, on in want)
    return f"""
{step_header(3, 4, "What do you want to work with next?", "Optional. It helps PathFinder tell apart families that use the same tools.")}
<div class="pad" style="margin-top:18px"><div class="row"><span class="t-section">Keep working with</span><span class="sp"></span><span class="t-cap muted">7 of 8 kept</span></div>
<p class="t-small muted" style="margin-top:4px">Untick anything you'd rather leave behind.</p>
<div class="chips" style="margin-top:8px">{keep_html}</div></div>
<div class="pad" style="margin-top:20px"><span class="t-section">Want to try</span>
<p class="t-small muted" style="margin-top:4px">Suggested from what people with your skills also use.</p>
<div class="search" style="margin-top:10px;height:48px">{icon("search", 20)}Search all skills</div>
<div class="chips" style="margin-top:8px">{want_html}</div></div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:30px;display:flex;flex-direction:column;align-items:center;gap:4px">
<div class="btn primary">Find my matches</div><div class="btn text" style="justify-content:center">Skip this step</div></div>"""


# ---------------------------------------------------------------------------
# Matches
# ---------------------------------------------------------------------------
def top_card(k="data", inline_word=True):
    f = FAM[k]
    return f"""<div class="fill glowcard" style="border-radius:24px;padding:20px 20px 16px;position:relative;overflow:hidden">
<svg width="140" height="140" viewBox="0 0 140 140" style="position:absolute;right:-30px;top:-34px;opacity:.16" aria-hidden="true">
<path d="M0 100 C 40 100, 50 40, 140 40" style="fill:none;stroke:#fff;stroke-width:14"/></svg>
<div class="row gap8"><span class="t-small" style="color:var(--on-primary-soft)">Closest match</span></div>
<div class="row" style="margin-top:6px;align-items:flex-end"><div class="row gap8">{icon(k, 26, "#fff", 2)}<span class="t-display" style="color:#fff">{esc(f["name"])}</span></div>
<span class="sp"></span><span class="t-num" style="font-size:40px;line-height:40px;color:#fff">44%</span></div>
<p class="t-small" style="margin-top:6px;color:var(--on-primary-soft);text-align:right">Partial resemblance</p>
<p class="t-small" style="margin-top:8px;color:#fff;font-weight:600">Close call between Data &amp; AI and Web development</p>
<p class="t-small" style="margin-top:4px;color:var(--on-primary-soft)">Python, SQL and Pandas carry most of this match.</p>
<div class="row gap8" style="margin-top:6px;height:48px;color:#fff">{icon("info", 20, "#fff")}<span class="t-small semi">What does this score mean?</span></div>
<div class="btn onfill" style="margin-top:4px;justify-content:space-between;padding:0 18px">Explore this route{icon("chev", 20, "#0369A1")}</div></div>"""


def match_row(k, reason, open_=False):
    p = SCORES[k]
    f = FAM[k]
    return f"""<div class="card" style="padding:14px 14px 14px 16px;border-radius:18px">
<div class="row gap12">{fam_icon(k, 24)}<div style="flex:1;min-width:0"><div class="t-body med">{esc(f["name"])}</div>
<div class="t-cap muted">{reason}</div></div>
<div style="text-align:right"><div class="t-num" style="font-size:20px;color:var(--accent)">{p}%</div><div class="t-cap muted">{word(p).split(" ")[0] if p >= 10 else "Little"}</div></div>
<div style="color:var(--muted);margin-left:2px">{icon("chevdown" if not open_ else "chevdown", 20, "currentColor", 2, 'style="transform:rotate(' + ("180" if open_ else "0") + 'deg)"')}</div></div>
<div style="margin-top:10px;margin-left:36px">{track_bar(k, p * 2 if p < 50 else 100, None, 5)}</div></div>"""


CARD_H = 344
ROW_H = 88
REASONS = {"web": "JavaScript and SQL lead here", "systems": "Little overlap with your skills yet",
           "devops": "Little overlap with your skills yet", "mobile": "Little overlap with your skills yet",
           "game": "Little overlap with your skills yet", "data": ""}
REASONS["systems"] = "Little overlap with your skills yet"


def matches(theme, annotate=True, reveal_frame=False):
    # rows laid out absolutely so the branches can be drawn under them
    top = 146
    card_h = CARD_H
    row_h = ROW_H
    xs = 30
    y_card = top + 56
    rows_y = [y_card + card_h + 14 + i * (row_h + 10) for i in range(5)]
    svg = glow_defs()
    # trunk
    y_end = rows_y[-1] + 40
    svg += f'<path d="M{xs} {top + 18} V{y_end}" style="fill:none;stroke:var(--trunk);stroke-width:3" stroke-linecap="round"/>'
    # closest branch
    yc = y_card + 40
    svg += cased(f"M{xs} {yc - 30} C {xs} {yc - 8}, {xs + 4} {yc}, {xs + 22} {yc} H74", "var(--l-data)", 6)
    svg += fstop("data", xs + 21, yc, 10, filled=True, sw=3, glow=True)
    for k, y in zip(RANK[1:], rows_y):
        yy = y + 30
        wdt = 2.5 + 4 * (SCORES[k] / 50)
        svg += cased(f"M{xs} {yy - 26} C {xs} {yy - 8}, {xs + 4} {yy}, {xs + 20} {yy} H72", f"var(--l-{k})", round(wdt, 1))
        r = 5 + 6 * (SCORES[k] / 50) ** 0.7
        svg += fstop(k, xs + 20, yy, round(r, 1), False, 2.8)
    svg += you(xs, top + 18, 9, False)
    rows = "".join(f'<div style="position:absolute;left:68px;right:20px;top:{y}px">{match_row(k, REASONS[k])}</div>' for k, y in zip(RANK[1:], rows_y))
    a = ""
    if annotate:
        a = ('<div class="annot" style="left:170px;top:140px">Families branch off the trunk: alternatives, not a sequence</div>'
             '<div class="annot right" style="top:742px">Track bar ends in the family\'s stop</div>')
    return f"""
<div class="pad" style="padding-top:8px"><div class="t-display">Your matches</div>
<p class="t-body muted" style="margin-top:6px">Based on 8 skills, a bachelor's degree and 2 years of coding.</p></div>
<svg width="412" height="915" viewBox="0 0 412 915" style="position:absolute;left:0;top:0" aria-hidden="true">{svg}</svg>
<div style="position:absolute;left:58px;top:{top + 8}px" class="t-small semi">You are here</div>
<div style="position:absolute;left:68px;right:20px;top:{y_card}px" id="topcard">{top_card()}</div>
{rows}
{a}
{bnav("Matches")}"""


def matches_open(theme, annotate=True):
    """Scrolled: Web development row open, with Compare."""
    roles = ["Front-end developer", "Back-end developer", "Full-stack developer"]
    rl = '<svg width="300" height="110" viewBox="0 0 300 110">'
    rl += '<path d="M10 14V96" style="stroke:var(--l-web);stroke-width:3" stroke-linecap="round"/>'
    for i, r in enumerate(roles):
        y = 14 + i * 41
        rl += fstop("web", 10, y, 6, False, 2.6) + f'<text x="28" y="{y + 5}" style="font:500 15px DM Sans,system-ui,sans-serif;fill:var(--ink)">{r}</text>'
    rl += "</svg>"
    have = "".join(f'<span class="chip green" style="height:36px">{icon("check", 14, "currentColor", 2.6)}{s}</span>' for s in ["JavaScript", "SQL", "PostgreSQL", "Git"])
    add = "".join(f'<span class="chip soft" style="height:36px">{icon("flag", 14, "currentColor", 2.2)}{s}</span>' for s in ["TypeScript", "React", "Node.js"])
    svg = glow_defs()
    svg += '<path d="M34 0 V915" style="fill:none;stroke:var(--trunk);stroke-width:3"/>'
    svg += cased("M34 92 C 34 110, 38 118, 52 118 H66", "var(--l-web)", 5.5)
    svg += fstop("web", 52, 118, 10, False, 3, glow=True)
    for k, yy in [("systems", 640), ("devops", 734), ("mobile", 828)]:
        svg += cased(f"M34 {yy - 26} C 34 {yy - 8}, 38 {yy}, 52 {yy} H66", f"var(--l-{k})", 3)
        svg += fstop(k, 52, yy, 6.5, False, 2.8)
    a = ('<div class="annot" style="right:26px;top:150px;max-width:150px">Compare, at the foot of this row, opens a sheet to pick the second family</div>' if annotate else "")
    return f"""
<svg width="412" height="915" viewBox="0 0 412 915" style="position:absolute;left:0;top:0" aria-hidden="true">{svg}</svg>
<div style="position:absolute;left:60px;right:20px;top:40px" class="card">
<div style="padding:14px 14px 0 16px"><div class="row gap12">{fam_icon("web", 24)}<div style="flex:1"><div class="t-body med">Web development</div><div class="t-cap muted">JavaScript and SQL lead here</div></div>
<div style="text-align:right"><div class="t-num" style="font-size:20px;color:var(--accent)">38%</div><div class="t-cap muted">Partial</div></div>
<div style="color:var(--muted)">{icon("chevdown", 20, "currentColor", 2, 'style="transform:rotate(180deg)"')}</div></div>
<div style="margin-top:10px;margin-left:36px">{track_bar("web", 76, None, 5)}</div></div>
<div style="padding:16px">
<p class="t-small semi">Common roles</p><div style="margin-top:8px">{rl}</div>
<p class="t-small semi" style="margin-top:6px">You already have</p><div class="chips" style="margin-top:4px">{have}</div>
<p class="t-small semi" style="margin-top:10px">Worth adding</p><div class="chips" style="margin-top:4px">{add}</div>
<div class="row gap8" style="margin-top:14px"><div class="btn secondary" style="height:48px;flex:1">{icon("compare", 20)}Compare</div><div class="btn primary" style="height:48px;flex:1">Open details</div></div>
</div></div>
<div style="position:absolute;left:60px;right:20px;top:600px">{match_row("systems", REASONS["systems"])}</div>
<div style="position:absolute;left:60px;right:20px;top:694px">{match_row("devops", REASONS["devops"])}</div>
<div style="position:absolute;left:60px;right:20px;top:788px">{match_row("mobile", REASONS["mobile"])}</div>
{a}
{bnav("Matches")}"""
