"""Draft 4 screens, part C: share card, widget, empty, error and reduced-motion states, large screens,
local character options and the system sheet."""
from kit import *
from kit import LIGHT, DARK
import screens_a as A
import screens_b as B
from screens_a import SCORES, RANK, word


# ---------------------------------------------------------------------------
# Share card: 1080 x 1350 image, drawn here at 0.4 (432 x 540)
# ---------------------------------------------------------------------------
def mini_map(w, h, keys, scores, x0=34, label=True, you_label=True, label_w=150):
    cy = h / 2
    n = len(keys)
    ys = [cy + (i - (n - 1) / 2) * (h - 30) / max(n - 1, 1) for i in range(n)]
    xe = w - (label_w if label else 30)
    s = glow_defs()
    order = sorted(range(n), key=lambda i: abs(ys[i] - cy), reverse=True)
    lead = max(keys, key=lambda k: scores[k])
    for i in order:
        k = keys[i]
        wdt = 4
        d = f"M{x0} {cy} H{x0 + 30} C {x0 + 70} {cy}, {x0 + 50} {ys[i]:.1f}, {x0 + 100} {ys[i]:.1f} H{xe}"
        s += cased(d, f"var(--l-{k})", round(min(wdt, 7), 1))
    for i, k in enumerate(keys):
        s += fstop(k, xe, round(ys[i], 1), 8 if k == lead else 7, k == lead, 3, k == lead)
        if label:
            s += f'<text x="{xe + 18}" y="{ys[i] + 5:.1f}" style="font:600 14px DM Sans,system-ui,sans-serif;fill:var(--ink)">{esc(FAM[k]["name"])}</text>'
    s += you(x0 - 10, cy, 8, you_label, 24)
    return f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" aria-hidden="true">{s}</svg>'


def share_card(theme):
    top3 = RANK[:3]
    rows = "".join(
        f'<div class="row gap12" style="padding:9px 0;border-top:1px solid var(--line)">{fam_icon(k, 22)}'
        f'<div style="flex:1" class="t-body semi">{FAM[k]["name"]}</div>'
        f'{A.score(SCORES[k], 24, "var(--ink)", "var(--muted)", "t-small")}</div>' for k in top3)
    return f"""<div class="theme-{theme}" style="width:432px;height:540px;border-radius:18px;overflow:hidden;background:var(--bg);color:var(--ink);padding:26px 26px 20px;
position:relative;font-variant-numeric:tabular-nums;box-shadow:0 30px 60px -24px rgba(12,30,50,.5)">
<div class="row gap8">{A.logo(30)}<span class="t-section semi">PathFinder</span><span class="sp"></span><span class="t-small muted">19 Dec 2026</span></div>
<div class="t-display" style="margin-top:16px">My closest routes</div>
<div class="card" style="margin-top:12px;border-radius:20px;padding:4px 0;display:flex;justify-content:center">{mini_map(372, 132, top3, SCORES, x0=30, label_w=176)}</div>
<div style="margin-top:8px">{rows}</div>
<p class="t-cap muted" style="position:absolute;left:26px;right:26px;bottom:18px">Scores show how closely my skills resemble developers in the Stack Overflow 2023 to 2025 surveys. They are not job odds.</p>
</div>"""


# ---------------------------------------------------------------------------
# Widget: 2 x 2 and 4 x 2 on a launcher
# ---------------------------------------------------------------------------
def launcher(theme):
    wall = ("linear-gradient(165deg,#9CC9E4 0%,#D7E9F4 45%,#F4E6D2 100%)" if theme == "light"
            else "linear-gradient(165deg,#0B2233 0%,#123247 55%,#2A2433 100%)")
    small = f"""<div style="width:170px;height:170px;border-radius:28px;background:var(--surface);padding:16px;position:relative;box-shadow:0 10px 24px -14px rgba(0,0,0,.45)">
<div class="row gap8">{fam_icon("data", 22)}<span class="t-cap muted">Closest route</span></div>
<div class="t-title" style="margin-top:10px">Data &amp; AI</div>
<div style="margin-top:6px">{A.score(44, 34, "var(--ink)", "var(--muted)", "t-small")}</div>
<svg width="64" height="40" viewBox="0 0 64 40" style="position:absolute;right:12px;bottom:12px" aria-hidden="true">{glow_defs()}{cased("M6 30 H18 C 30 30, 26 12, 40 12 H52", "var(--l-data)", 4)}{fstop("data", 52, 12, 6, True, 2.5, True)}{you(6, 30, 5, False)}</svg></div>"""
    wide = f"""<div style="width:356px;height:170px;border-radius:28px;background:var(--surface);padding:14px 16px;box-shadow:0 10px 24px -14px rgba(0,0,0,.45);display:flex;gap:6px">
<div style="flex:1">{mini_map(190, 142, A.ALPHA, SCORES, 24, False, False)}</div>
<div style="width:132px;display:flex;flex-direction:column;justify-content:center;gap:8px">
{''.join(f'<div class="row gap8" style="align-items:flex-start">{fam_icon(k, 18)}<div style="flex:1"><div class="t-cap semi">{FAM[k]["short"]}</div>{A.score(SCORES[k], 13, "var(--ink)", "var(--muted)", "t-cap")}</div></div>' for k in RANK[:3])}
<span class="t-cap muted">From 19 Dec 2026</span></div></div>"""
    icons = "".join(f'<div style="width:60px;height:60px;border-radius:20px;background:rgba(255,255,255,{.55 if theme == "light" else .12})"></div>' for _ in range(4))
    return f"""<div style="position:absolute;inset:0;background:{wall}"></div>
<div style="position:absolute;left:28px;right:28px;top:90px;display:flex;flex-direction:column;gap:22px">
<div class="row gap16">{small}<div style="display:grid;grid-template-columns:60px 60px;gap:24px 26px;margin-left:12px">{icons}</div></div>
{wide}</div>
<div style="position:absolute;left:28px;right:28px;bottom:60px;height:64px;border-radius:32px;background:rgba(255,255,255,{.5 if theme == "light" else .1})"></div>"""


# ---------------------------------------------------------------------------
# Empty and error states
# ---------------------------------------------------------------------------
def dotted_route():
    s = glow_defs() + '<path d="M40 70 C 120 70, 110 30, 190 30 H260" style="fill:none;stroke:var(--route-light);stroke-width:4;stroke-dasharray:2 9" stroke-linecap="round"/>'
    s += you(40, 70, 9, False) + '<circle cx="262" cy="30" r="9" style="fill:var(--surface);stroke:var(--route-light);stroke-width:3"/>'
    return f'<svg width="300" height="100" viewBox="0 0 300 100" aria-hidden="true">{s}</svg>'


def empty_matches(theme):
    return f"""
<div class="pad" style="padding-top:8px"><div class="t-display">Your matches</div></div>
<div class="pad" style="position:absolute;top:250px;left:0;right:0;text-align:center;display:flex;flex-direction:column;align-items:center">
{dotted_route()}<div class="t-title" style="margin-top:18px">No matches yet</div>
<p class="t-body muted balance" style="margin-top:8px;max-width:300px">Tell PathFinder what you've worked with and your routes will appear here.</p>
<div class="btn primary" style="margin-top:24px">Build my profile</div></div>
{bnav("Matches")}"""


def empty_journey(theme):
    return f"""
<div class="pad" style="padding-top:8px"><div class="t-display">Your journey</div></div>
<div class="pad" style="position:absolute;top:250px;left:0;right:0;text-align:center;display:flex;flex-direction:column;align-items:center">
{dotted_route()}<div class="t-title" style="margin-top:18px">No routes saved yet</div>
<p class="t-body muted balance" style="margin-top:8px;max-width:310px">Your journey starts with your first match. Each later run adds a point to the chart.</p>
<div class="btn primary" style="margin-top:24px">Build my profile</div></div>
{bnav("Journey")}"""


def error_model(theme):
    return f"""
<div class="pad" style="padding-top:60px;display:flex;flex-direction:column;align-items:flex-start">
<div style="width:72px;height:72px;border-radius:22px;background:var(--soft);display:flex;align-items:center;justify-content:center;color:var(--accent)">{icon("broken", 40, "currentColor", 2.2)}</div>
<div class="t-display" style="margin-top:22px">PathFinder can't open its model</div>
<p class="t-body muted" style="margin-top:10px">The file it uses to work out matches is damaged. Your answers, runs and saved families are safe. Updating or reinstalling PathFinder from Google Play repairs it.</p></div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:36px;display:flex;flex-direction:column;gap:12px">
<div class="btn secondary">Open earlier results</div><div class="btn primary">{icon("external", 20, "#fff")}Open Google Play</div></div>"""


def reduced_motion_note():
    return """<h2>What changes with animations removed</h2><ul>
<li>Home: the six routes are drawn at once and the FLOW pulse never runs.</li>
<li>Skills: the live strip's stops jump to their new size; the leader still changes with <code>Feel.LEAD</code> and the hint still names it.</li>
<li>Matches: no trunk growth, stagger or count-up. The results appear finished and "Your map is ready" is still announced; <code>ARRIVE</code> falls back to one <code>CONFIRM</code>.</li>
<li>Career family: no container transform and no parallax in the pager; pages cut. Predictive back still previews the screen behind, without scaling.</li>
<li>Planner: the projected score is set, not rolled. Journey: the Replay button is not shown.</li></ul>"""


# ---------------------------------------------------------------------------
# Large screens
# ---------------------------------------------------------------------------
def rail(active="Matches"):
    items = [("route", "Matches"), ("journey", "Journey"), ("person", "Profile")]
    out = f'<div style="width:96px;height:100%;background:var(--surface);box-shadow:1px 0 0 var(--line);display:flex;flex-direction:column;align-items:center;padding-top:52px;gap:18px">{A.logo(40)}<div style="height:20px"></div>'
    for ic, lab in items:
        on = lab == active
        out += (f'<div style="display:flex;flex-direction:column;align-items:center;gap:4px;font-size:13px;font-weight:600;color:{"var(--accent)" if on else "var(--muted)"}">'
                f'<span style="width:56px;height:32px;border-radius:16px;display:flex;align-items:center;justify-content:center;{"background:var(--soft)" if on else ""}">{icon(ic, 24)}</span>{lab}</div>')
    return out + "</div>"


def tablet(theme):
    rows = "".join(f'<div style="margin-top:10px">{A.match_row(k, A.REASONS[k])}</div>' for k in RANK[1:5])
    effects = "".join(B.effect_row(s, p, "data") for s, p in [("Python", 14), ("Pandas", 11), ("SQL", 7), ("NumPy", 5)])
    return f"""<div style="position:absolute;inset:0;display:flex">
{rail()}
<div style="width:440px;padding:48px 28px 0 32px;position:relative">
<div class="t-display">Your matches</div><p class="t-small muted" style="margin-top:4px">Based on 8 skills, a bachelor's degree and 2 years of coding.</p>
<div style="margin-top:16px">{A.top_card()}</div>{rows}</div>
<div style="flex:1;padding:44px 28px 0 8px">
<div class="fill" style="border-radius:28px;padding:22px 26px;position:relative">
<div class="row">{B.pager_dots()}<span class="sp"></span><div class="row gap8" style="height:44px;padding:0 16px;border-radius:22px;background:rgba(255,255,255,.16);color:#fff;font-weight:600">{icon("bookmark", 20, "#fff")}Save</div></div>
<div class="row gap8" style="margin-top:10px">{icon("data", 30, "#fff")}<span class="t-hero" style="color:#fff">Data &amp; AI</span><span class="sp"></span>{A.score(44, 44, "#fff", "var(--on-primary-soft)", "t-body")}</div>
<p class="t-small" style="color:var(--on-primary-soft);margin-top:4px">Resemblance to developers in this family</p></div>
<div style="display:flex;gap:24px;margin-top:22px">
<div style="flex:1"><div class="t-section">Why it fits you</div><div style="margin-top:6px">{effects}</div></div>
<div style="width:300px"><div class="t-section">Plan this route</div>
<p class="t-small muted" style="margin-top:6px">Three stops add about 21 points. Points are resemblance, not job odds.</p>
<div class="btn primary" style="margin-top:14px">{icon("route", 22, "#fff")}Plan this route</div>
<div class="btn secondary" style="margin-top:10px">{icon("compare", 20)}Compare</div></div></div></div></div>"""


def fold(theme):
    rows = "".join(f'<div style="margin-top:10px">{A.match_row(k, A.REASONS[k])}</div>' for k in RANK[1:4])
    return f"""<div style="position:absolute;inset:36px 0 0 0;display:flex">
<div style="width:340px;padding:12px 16px 0 24px">
<div class="t-display">Your matches</div><div style="margin-top:14px">{A.top_card()}</div>{rows}</div>
<div style="width:1px;background:var(--line)"></div>
<div style="flex:1;padding:12px 24px 0 20px">
<div class="fill" style="border-radius:24px;padding:18px 20px">
{B.pager_dots()}<div class="row gap8" style="margin-top:8px">{icon("data", 26, "#fff")}<span class="t-display" style="color:#fff">Data &amp; AI</span></div>
<div style="margin-top:6px">{A.score(44, 38, "#fff", "var(--on-primary-soft)", "t-body")}</div><p class="t-cap" style="color:var(--on-primary-soft)">Resemblance to developers in this family</p></div>
<div class="t-section" style="margin-top:18px">Why it fits you</div>
{''.join(B.effect_row(s, p, "data") for s, p in [("Python", 14), ("Pandas", 11), ("SQL", 7)])}
<div class="btn primary" style="margin-top:16px">Plan this route</div></div></div>
{bnav("Matches")}"""


# ---------------------------------------------------------------------------
# Local character: two options, side by side
# ---------------------------------------------------------------------------
def local_a(theme):
    return f"""
<div class="pad row gap12" style="height:64px">{A.logo()}<span class="t-title">PathFinder</span></div>
<div class="card" style="margin:0 24px;border-radius:28px;padding:4px 0;display:flex;justify-content:center">{A.home_map(theme, SCORES, plates=True)}</div>
<div class="pad" style="margin-top:22px"><p class="t-small muted">Your map, from 19 Dec 2026</p>
<div class="t-display" style="margin-top:6px">Your closest route is Data &amp; AI</div>
<p class="t-body muted" style="margin-top:10px">Each line carries a route plate, as on Nairobi's matatu map, so a family can be named without its colour.</p></div>
<div class="pad" style="position:absolute;left:0;right:0;bottom:40px"><div class="btn primary">See my matches</div></div>"""


def local_b(theme):
    return f"""
<div class="pad row" style="margin-left:-12px;padding-top:2px"><div class="iconbtn">{icon("back")}</div><span class="t-small muted">Plan your route</span></div>
<div class="pad"><div class="t-display">Three stages to Data &amp; AI</div>
<p class="t-body muted" style="margin-top:8px">Each stage is a skill to learn. Board at your stage: you already have 8 skills.</p></div>
<div class="card" style="margin:16px 24px 0;padding:14px 16px"><p class="t-cap muted">Next stage</p><div class="row"><span class="t-body semi">Scikit-Learn</span><span class="sp"></span><span class="t-small accent semi">about +9 points</span></div></div>
<div class="card" style="margin:10px 24px 0;padding:14px 16px"><p class="t-cap muted">Stage 2</p><div class="row"><span class="t-body semi">Torch/PyTorch</span><span class="sp"></span><span class="t-small accent semi">about +7 points</span></div></div>
<div class="pad" style="margin-top:18px"><p class="t-small muted">Other screens would follow: "Step 1 of 4" stays, but Matches reads "Your stage" for the origin and Journey "stages passed".</p></div>"""


# ---------------------------------------------------------------------------
# System sheet: tokens, lines, shapes, icons, data graphics
# ---------------------------------------------------------------------------
def system_sheet(contrast_rows):
    def sw(t, theme):
        cells = ""
        for k, v in t.items():
            if k.startswith("l_"):
                continue
            cells += (f'<div style="display:flex;align-items:center;gap:8px;font-size:12px"><span style="width:28px;height:28px;border-radius:8px;background:{v};box-shadow:inset 0 0 0 1px rgba(0,0,0,.12)"></span>'
                      f'<span><b>{k.replace("_", "-")}</b><br>{v}</span></div>')
        return f'<div style="display:grid;grid-template-columns:repeat(4,1fr);gap:10px">{cells}</div>'

    def lines(theme):
        out = ""
        for f in FAMILIES:
            k = f[0]
            out += (f'<div class="row gap16" style="padding:10px 0;border-top:1px solid var(--line)">'
                    f'<span style="width:150px" class="t-small semi">{esc(f[1])}</span>'
                    f'<svg width="200" height="36" viewBox="0 0 200 36" aria-hidden="true">{glow_defs()}'
                    f'<path d="M0 8H200" style="stroke:var(--grid);stroke-width:10"/>'
                    f'{cased("M8 22 H120 C 140 22, 140 10, 160 10 H170", f"var(--l-{k})", 5)}'
                    f'{fstop(k, 38, 22, 5, False, 2.6)}{fstop(k, 82, 22, 8, False, 3)}{fstop(k, 174, 10, 9, True, 3, True)}</svg>'
                    f'<span style="width:40px">{fam_icon(k, 24)}</span><span class="t-cap muted" style="width:90px">{f[5]}</span>'
                    f'<span class="t-cap muted">{f[3] if theme == "light" else f[4]}</span></div>')
        return out

    graphics = f"""<div class="row gap16" style="align-items:flex-start;flex-wrap:wrap">
<div style="width:240px"><p class="t-small semi">Score, shown once</p><div style="margin-top:10px">{A.score(44, 28)}</div><div style="margin-top:8px">{A.score(38, 20, "var(--ink)", "var(--muted)", "t-cap")}</div><div style="margin-top:8px">{A.score(7, 20, "var(--ink)", "var(--muted)", "t-cap")}</div></div>
<div><p class="t-small semi">History, six lines with end stops</p>{B.journey_chart(340, 180)}</div></div>"""

    def theme_block(theme, t):
        return f"""<div class="theme-{theme}" style="background:var(--bg);color:var(--ink);border-radius:24px;padding:24px;width:560px">
<p class="t-title">{"Light" if theme == "light" else "Dark"}</p>
<p class="t-small semi" style="margin:14px 0 8px">Roles</p>{sw(t, theme)}
<p class="t-small semi" style="margin:18px 0 4px">Family lines: colour, stop shape, icon</p>{lines(theme)}
<p class="t-small semi" style="margin:18px 0 8px">Depth</p>
<div class="row gap12"><div class="fill glowcard" style="border-radius:20px;padding:16px;width:200px"><span class="t-small">Primary fill</span><div style="margin-top:4px">{A.score(44, 28, "#fff", "var(--on-primary-soft)", "t-small")}</div></div>
<div class="card" style="padding:16px;width:200px"><span class="t-small">Card</span><div class="t-cap muted">{"Tinted shadow" if theme == "light" else "Lighter surface and 1dp line"}</div></div></div>
<p class="t-small semi" style="margin:18px 0 8px">Data graphics</p>{graphics}</div>"""

    return (f'<div class="board">{theme_block("light", LIGHT)}</div><div class="board">{theme_block("dark", DARK)}</div>')
