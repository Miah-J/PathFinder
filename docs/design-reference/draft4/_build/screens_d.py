"""Draft 4 screens, part D: 200% text for the four densest screens.

Sizes follow Android 14 and later, which scales large text less than small text (non-linear font scaling).
At 200% the type here is: caption 13 to 24, small 14 to 28, body 16 to 32, section 18 to 30, title 20 to 32,
display 30 to 40, hero 36 to 44, the big score 40 to 52. These are close approximations of the platform curve.
Layouts flow (no fixed positions), so the browser wraps them as the phone would.
"""
from kit import *
from screens_a import SCORES, RANK, REASONS, score

XL_CSS = """<style>
.xl .t-cap{font-size:24px;line-height:32px}
.xl .t-small{font-size:28px;line-height:36px}
.xl .t-body{font-size:32px;line-height:42px}
.xl .t-section{font-size:30px;line-height:38px}
.xl .t-title{font-size:32px;line-height:40px}
.xl .t-display{font-size:40px;line-height:48px}
.xl .t-hero{font-size:44px;line-height:52px}
.xl .chip{height:auto;min-height:56px;font-size:28px;line-height:34px;padding:8px 20px 8px 14px;white-space:normal;margin:5px 0}
.xl .btn{height:auto;min-height:64px;font-size:30px;line-height:38px;padding:12px 18px;text-align:center}
.xl .search{height:64px;font-size:28px}
.xl .score{gap:10px}
.xl .tabs{display:flex;gap:8px;overflow:hidden;padding:4px;background:var(--soft);border-radius:14px;white-space:nowrap}
.xl .tabs div{flex:none;min-height:64px;padding:6px 16px;border-radius:11px;display:flex;flex-direction:column;justify-content:center;font-size:28px;line-height:32px;font-weight:600}
.xl .tabs div small{font-size:22px;line-height:26px;font-weight:500;color:var(--muted)}
.xl .tabs div.on{background:var(--surface);color:var(--accent)}
.fadeR{position:absolute;right:0;top:0;bottom:0;width:56px;background:linear-gradient(90deg,transparent,var(--bg))}
</style>"""


def xl(inner):
    return XL_CSS + f'<div class="xl">{inner}</div>'


def back_row(label="Back", title=None):
    t = f'<span class="t-small muted">{title}</span>' if title else ""
    return f'<div class="pad row gap8" style="margin-left:-12px;min-height:56px"><div class="iconbtn" aria-label="{label}">{icon("back", 28)}</div>{t}</div>'


# ---------------------------------------------------------------------------
# Skills
# ---------------------------------------------------------------------------
LANGS = ["Python", "SQL", "JavaScript", "HTML/CSS", "TypeScript", "Java", "Bash/Shell", "C#"]
PICKED = {"Python", "SQL"}


def _chips(names):
    out = ""
    for n in names:
        on = n in PICKED
        out += (f'<span class="chip{" on" if on else ""}">{icon("check" if on else "plus", 22, "currentColor", 2.6)}{n}</span>')
    return f'<div class="chips" style="gap:0 10px">{out}</div>'


def _tabs():
    return ('<div style="position:relative"><div class="tabs">'
            '<div class="on">Languages<small>3 picked</small></div><div>Databases<small>1 picked</small></div>'
            '<div>Tools<small>2 picked</small></div><div>Frameworks<small>2 picked</small></div></div><div class="fadeR"></div></div>')


def _skills_footer():
    tray = "".join(f'<span class="chip on" style="min-height:52px">{s}{icon("close", 20, "#fff", 2.4)}</span>' for s in ["Python", "SQL", "Pandas"])
    return f"""<div style="position:absolute;left:0;right:0;bottom:0;background:var(--surface);box-shadow:0 -1px 0 var(--line);padding:12px 24px 34px;z-index:8">
<div style="display:flex;gap:10px;overflow:hidden;white-space:nowrap;position:relative">{tray}<div class="fadeR" style="background:linear-gradient(90deg,transparent,var(--surface))"></div></div>
<p class="t-small" style="margin-top:8px">Closest so far: Data &amp; AI.</p>
<div class="btn primary" style="margin-top:10px">Continue</div></div>"""


def skills_xl_top(theme):
    body = f"""{back_row("Back")}
<div class="pad"><p class="t-small muted">Step 2 of 4</p>
<div class="t-display" style="margin-top:4px">What have you worked with?</div></div>
<div class="pad" style="margin-top:14px"><div class="search">{icon("search", 26)}Search</div></div>
<div class="pad" style="margin-top:12px">{_tabs()}</div>
<div class="pad" style="margin-top:12px">{_chips(LANGS[:4])}</div>
{_skills_footer()}"""
    a = ('<div class="annot right" style="top:76px">Intro line and long search hint dropped from 150%</div>'
         '<div class="annot right" style="top:520px">Tabs scroll sideways; each keeps its count under the name</div>'
         '<div class="annot right" style="top:556px">Live strip gives way to the text hint from 130%</div>')
    return xl(body) + a


def skills_xl_scrolled(theme):
    body = f"""<div style="background:var(--bg);padding-top:6px;box-shadow:0 1px 0 var(--line)">
<div class="pad"><div class="search">{icon("search", 26)}Search</div></div>
<div class="pad" style="margin-top:12px;padding-bottom:12px">{_tabs()}</div></div>
<div class="pad" style="margin-top:12px">{_chips(LANGS)}</div>
{_skills_footer()}"""
    a = ('<div class="annot right" style="top:520px">Header scrolled away; search and tabs stay pinned</div>'
         '<div class="annot right" style="top:556px">Chips wrap, one or two a row; long names wrap inside the chip</div>')
    return xl(body) + a


# ---------------------------------------------------------------------------
# Matches
# ---------------------------------------------------------------------------
TRUNK = '<div style="position:absolute;left:30px;top:0;bottom:0;width:3px;background:var(--trunk);border-radius:2px"></div>'


def _branch(k, filled=False, top=34):
    svg = (f'<svg width="60" height="40" viewBox="0 0 60 40" style="position:absolute;left:-60px;top:{top - 20}px" aria-hidden="true">'
           f'{glow_defs() if filled else ""}{cased("M24 0 C 24 14, 28 20, 42 20 H60", f"var(--l-{k})", 4)}{fstop(k, 42, 20, 8 if filled else 7, filled, 3, filled)}</svg>')
    return svg


def _xl_row(k):
    return f"""<div style="position:relative;margin:14px 20px 0 64px">{_branch(k)}<div class="card" style="padding:16px 16px 16px 18px">
<div class="row gap12" style="align-items:flex-start">{fam_icon(k, 30)}<div class="t-body med" style="flex:1;min-width:0">{inline_name(FAM[k]["name"])}</div>{icon("chevdown", 28, "var(--muted)", 2)}</div>
<div style="margin-top:6px">{score(SCORES[k], 32, "var(--ink)", "var(--muted)", "t-small")}</div>
<p class="t-small muted" style="margin-top:4px">{REASONS[k]}</p></div></div>"""


def inline_name(n):
    return esc(n).replace(" &amp; ", "&nbsp;&amp; ")


def matches_xl_top(theme):
    body = f"""<div class="pad"><div class="t-display">Your matches</div>
<p class="t-body muted" style="margin-top:6px">Based on 8 skills, a bachelor's degree and 2 years of coding.</p></div>
<div style="position:relative;margin-top:16px">{TRUNK}
<div style="margin-left:64px" class="t-small semi">You are here</div>
<div style="position:relative;margin:12px 20px 0 64px">{_branch("data", True, 40)}
<div class="fill glowcard" style="border-radius:24px;padding:20px">
<p class="t-small" style="color:var(--on-primary-soft)">Closest match</p>
<div class="row gap8" style="margin-top:4px;align-items:flex-start">{icon("data", 34, "#fff", 2)}<span class="t-display" style="color:#fff">Data&nbsp;&amp; AI</span></div>
<div style="margin-top:8px">{score(44, 52, "#fff", "var(--on-primary-soft)", "t-body")}</div>
<p class="t-small semi" style="margin-top:10px;color:#fff">Close call between Data&nbsp;&amp; AI and Web development</p>
<p class="t-small" style="margin-top:6px;color:var(--on-primary-soft)">Python, SQL and Pandas carry most of this match.</p>
<div class="row gap8" style="min-height:56px;margin-top:6px;color:#fff">{icon("info", 28, "#fff")}<span class="t-small semi">What does this score mean?</span></div>
<div class="btn onfill" style="margin-top:10px">Explore this route</div>
</div></div>
{_xl_row("web")}</div>
{bnav("Matches").replace('class="bnav"', 'class="bnav" style="height:auto;min-height:104px"')}"""
    a = ('<div class="annot right" style="top:84px;max-width:120px">Subtitle wraps; nothing is cut</div>'
         '<div class="annot right" style="top:330px;max-width:130px">"Data &amp;" stays together; the score moves under the name, word beside it</div>')
    return xl(body) + a


def matches_xl_scrolled(theme):
    body = f"""<div style="position:relative">{TRUNK}
<div style="margin:8px 20px 0 64px" class="fill glowcard"><div style="padding:18px 20px">
<div class="row gap8" style="min-height:56px;color:#fff">{icon("info", 28, "#fff")}<span class="t-small semi">What does this score mean?</span></div>
<div class="btn onfill" style="margin-top:10px">Explore this route</div></div></div>
{_xl_row("web")}{_xl_row("systems")}</div>
{bnav("Matches").replace('class="bnav"', 'class="bnav" style="height:auto;min-height:104px"')}"""
    a = ('<div class="annot right" style="top:150px;max-width:120px">Buttons grow taller and wrap their label, never shrink it</div>'
         '<div class="annot right" style="top:780px;max-width:200px">Rows stack: name, then score, then reason</div>')
    return xl(body) + a


# ---------------------------------------------------------------------------
# Career family
# ---------------------------------------------------------------------------
def _effect(skill, pts, w):
    return f"""<div style="padding:12px 0;border-top:1px solid var(--line)">
<div class="t-body med">{skill}</div><div class="t-small accent semi">+{pts} points</div>
<div class="track" style="margin-top:8px;height:8px"><div style="position:absolute;left:0;top:0;bottom:0;width:{w}%;border-radius:4px;background:var(--l-data)"></div></div></div>"""


def _family_bar():
    return f"""<div style="position:absolute;left:0;right:0;bottom:0;padding:12px 24px 34px;background:var(--surface);box-shadow:0 -1px 0 var(--line);z-index:8" class="row gap12">
<div class="iconbtn" style="box-shadow:inset 0 0 0 1.5px var(--outline);border-radius:16px;width:64px;height:64px;color:var(--accent);flex:none" aria-label="Share summary">{icon("share", 28)}</div>
<div class="btn primary" style="flex:1">Plan this route</div></div>"""


def family_xl_top(theme):
    from screens_b import pager_dots
    body = f"""<div class="fill" style="margin-top:-36px;padding:44px 0 24px;border-radius:0 0 28px 28px">
<div class="pad row" style="margin-left:-6px;margin-top:-2px"><div class="iconbtn onfill" aria-label="Back">{icon("back", 28, "#fff")}</div><span class="sp"></span>
<div class="row gap8" style="min-height:56px;padding:0 18px;border-radius:28px;background:rgba(255,255,255,.16);color:#fff;font-weight:600;font-size:28px">{icon("bookmark", 26, "#fff")}Save</div></div>
<div class="pad" style="margin-top:8px">{pager_dots()}</div>
<div class="pad" style="margin-top:8px"><p class="t-small" style="color:var(--on-primary-soft)">Your closest match</p>
<div class="t-hero" style="color:#fff;margin-top:2px">Data&nbsp;&amp; AI</div>
<div style="margin-top:8px">{score(44, 52, "#fff", "var(--on-primary-soft)", "t-body")}</div>
<p class="t-cap" style="margin-top:4px;color:var(--on-primary-soft)">Resemblance to developers in this family</p>
<p class="t-small" style="margin-top:10px;color:var(--on-primary-muted)">Collect, clean and store data, look for patterns, build models that predict.</p></div></div>
<div class="pad" style="margin-top:20px"><div class="t-section">Why it fits you</div><p class="t-cap muted">With today's model</p>
<div style="margin-top:8px">{_effect("Python", 14, 88)}</div></div>
{_family_bar()}"""
    a = ('<div class="annot right" style="top:44px;max-width:110px;left:120px">Status bar sits on the hero fill</div>'
         '<div class="annot right" style="top:590px">At 200% the hero grows with its text and scrolls away with the page</div>')
    return xl(body) + a


def family_xl_scrolled(theme):
    body = f"""<div style="position:absolute;left:0;right:0;top:0;height:36px;background:var(--bg);z-index:4"></div>
<div class="pad" style="margin-top:6px"><div class="t-section">Why it fits you</div><p class="t-cap muted">With today's model</p>
<div style="margin-top:8px">{_effect("Python", 14, 88)}{_effect("Pandas", 11, 69)}{_effect("SQL", 7, 44)}</div>
<p class="t-small semi muted" style="margin-top:14px">Pulling you elsewhere</p>
<div style="padding:12px 0;border-top:1px solid var(--line)"><div class="t-body med">JavaScript</div><div class="t-small muted">about 4 points toward other families</div></div></div>
{_family_bar()}"""
    a = ('<div class="annot right" style="top:96px;max-width:130px">The caption moves under the heading</div>'
         '<div class="annot right" style="top:200px;max-width:120px">Skill and points stack, bar under both</div>'
         '<div class="annot right" style="top:780px">The bar stays pinned; Share keeps 64 dp</div>')
    return xl(body) + a


# ---------------------------------------------------------------------------
# Planner
# ---------------------------------------------------------------------------
def _plan_card(name, gain, note, share, state):
    tg = ""
    for lab in ["Learning", "Done"]:
        on = lab == state
        tg += (f'<div style="min-height:56px;border-radius:14px;display:flex;align-items:center;justify-content:center;gap:8px;font-size:28px;font-weight:600;'
               f'{"background:var(--primary);color:#fff" if on else "color:var(--ink);box-shadow:inset 0 0 0 1.5px var(--outline)"}">'
               f'{icon("check", 24, "#fff", 2.6) if on else ""}{lab}</div>')
    return f"""<div style="position:relative;margin:16px 20px 0 64px">
<svg width="60" height="40" viewBox="0 0 60 40" style="position:absolute;left:-52px;top:10px" aria-hidden="true">{fstop("data", 18, 20, 9, state == "Done", 3)}</svg>
<div class="card" style="padding:16px">
<div class="t-body semi">{name}</div><div class="t-small accent semi">about +{gain} points</div>
<p class="t-small muted" style="margin-top:4px">{note}</p><p class="t-small" style="margin-top:4px">{share}</p>
<div style="display:grid;gap:10px;margin-top:12px">{tg}</div>
<div class="row gap8 t-small accent semi" style="min-height:56px;margin-top:4px">Guide{icon("external", 24)}</div></div></div>"""


PLAN_LINE = '<div style="position:absolute;left:34px;top:0;bottom:0;width:5px;background:var(--l-data);border-radius:3px"></div>'


def planner_xl_top(theme):
    body = f"""{back_row("Back", "Plan your route")}
<div class="pad"><div class="t-display">To Data&nbsp;&amp; AI</div>
<div style="margin-top:8px">{score(44, 32)}<span class="t-small muted"> now</span></div>
<div style="margin-top:2px">{score(57, 32)}<span class="t-small muted"> with every stop below</span></div>
<p class="t-small muted" style="margin-top:8px">Points show how much closer your skills would be to developers in this family. They are not job odds.</p></div>
<div style="position:relative;margin-top:16px">{PLAN_LINE}
<div style="margin-left:64px" class="t-small semi">You, with 8 skills</div>
{_plan_card("Scikit-Learn", 9, "Trains and checks machine learning models in Python", "58% of Data &amp; AI developers use it", "Done")}</div>"""
    a = ('<div class="annot right" style="top:96px;max-width:120px">Each score takes its own line</div>'
         '<div class="annot right" style="top:434px;max-width:110px">Cards go full width beside the line</div>')
    return xl(body) + a


def planner_xl_scrolled(theme):
    body = f"""<div style="position:relative">{PLAN_LINE}
{_plan_card("Torch/PyTorch", 7, "Used to build and train deep learning models", "41% of Data &amp; AI developers use it", "Learning")}</div>
<div class="snack" style="bottom:36px;flex-wrap:wrap;font-size:28px;line-height:36px"><span>Scikit-Learn added to your answers</span><b>Update my matches</b></div>"""
    a = ('<div class="annot right" style="top:260px">Learning and Done stack, each 56 dp and full width</div>'
         '<div class="annot right" style="top:700px">The snackbar wraps and its action drops to its own line</div>')
    return xl(body) + a


def pair(fn_top, fn_scrolled, status_on_fill=False):
    out = ""
    for theme in ("light", "dark"):
        t = "Light" if theme == "light" else "Dark"
        out += phone(theme, fn_top(theme), label=f"{t}, top", status_on_fill=status_on_fill)
        out += phone(theme, fn_scrolled(theme), label=f"{t}, scrolled")
    return out
