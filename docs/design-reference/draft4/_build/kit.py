"""Shared kit for the Draft 4 artboards: tokens, CSS, route drawing and the page wrapper.

Run build.py to regenerate every artboard. Plain Python 3, no packages.
"""
import math

# ---------------------------------------------------------------------------
# Tokens. Draft 3 roles keep their values; new Draft 4 tokens are marked NEW.
# ---------------------------------------------------------------------------
LIGHT = {
    "bg": "#F0F9FF", "surface": "#FFFFFF", "raised": "#FFFFFF", "soft": "#E0F2FE",
    "line": "#BAE6FD", "outline": "#557F9E",            # outline NEW: borders of controls, 3:1+
    "ink": "#0C4A6E", "muted": "#475569", "accent": "#0369A1",
    "primary": "#0369A1", "primary_deep": "#0B5E8E",
    "grad_a": "#0B70AC", "grad_b": "#075A8C",           # NEW: two-stop primary fill
    "on_primary": "#FFFFFF", "on_primary_muted": "#F0F9FF", "on_primary_soft": "#E0F2FE",
    "banner": "#0C4A6E", "route_light": "#BAE6FD", "grid": "#E3F0F9",
    "trunk": "#64748B",                                  # NEW: the neutral "You" line
    "casing": "#FFFFFF",                                 # NEW: cased route stroke
    "track": "#E0F2FE",                                  # NEW: unfilled part of a track bar
    "green": "#15803D", "green_bg": "#DCFCE7", "green_ink": "#14532D", "green_icon": "#15803D",
    "disabled": "#E2EAF0", "disabled_ink": "#56657A",
    "danger": "#B42318", "danger_bg": "#FEF3F2",        # NEW: delete my data
}
DARK = {
    "bg": "#081620", "surface": "#132B3D", "raised": "#17344A", "soft": "#183A52",
    "line": "#27475F", "outline": "#6A93AF",
    "ink": "#E2F1FB", "muted": "#A3B6C4", "accent": "#6CC6F2",
    "primary": "#0B6FAB", "primary_deep": "#0A5C8F",
    "grad_a": "#0C70AC", "grad_b": "#09527F",
    "on_primary": "#FFFFFF", "on_primary_muted": "#F0F9FF", "on_primary_soft": "#E0F2FE",
    "banner": "#15405E", "route_light": "#2E5D7C", "grid": "#1A3447",
    "trunk": "#8CA0B3",
    "casing": "#132B3D",
    "track": "#183A52",
    "green": "#1C8A47", "green_bg": "#103224", "green_ink": "#9BEDBB", "green_icon": "#5ADB8E",
    "disabled": "#1B2D3C", "disabled_ink": "#8497A6",
    "danger": "#FDA29B", "danger_bg": "#3A1A1A",
}

# The six family lines. Colour says which family, shape repeats it for anyone who
# cannot tell the colours apart, weight and stop size say how strong the match is.
FAMILIES = [
    # key, label, short, light, dark, shape
    ("data", "Data & AI", "Data & AI", "#6D29DC", "#AF99F6", "diamond"),
    ("devops", "DevOps & cloud", "DevOps", "#066444", "#48E5BF", "square"),
    ("game", "Game & graphics", "Game", "#C1215D", "#F473B6", "triangle"),
    ("mobile", "Mobile development", "Mobile", "#B15106", "#F9BE24", "capsule"),
    ("systems", "Systems & embedded", "Systems", "#283B52", "#CBD6E4", "hexagon"),
    ("web", "Web development", "Web", "#0369A1", "#6CC6F2", "circle"),
]
FAM = {f[0]: {"key": f[0], "name": f[1], "short": f[2], "light": f[3], "dark": f[4], "shape": f[5]}
       for f in FAMILIES}
for _f in FAMILIES:
    LIGHT["l_" + _f[0]] = _f[3]
    DARK["l_" + _f[0]] = _f[4]

SHAPE_NAME = {"circle": "circle", "diamond": "diamond", "square": "square", "capsule": "capsule",
              "hexagon": "hexagon", "triangle": "triangle"}


def esc(s):
    return (s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"))


# ---------------------------------------------------------------------------
# CSS
# ---------------------------------------------------------------------------
def _vars(t):
    return ";".join(f"--{k.replace('_', '-')}:{v}" for k, v in t.items())


FONTS = ('<link rel="preconnect" href="https://fonts.googleapis.com">'
         '<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>'
         '<link href="https://fonts.googleapis.com/css2?family=DM+Sans:opsz,wght@9..40,400;9..40,500;9..40,600'
         '&family=Space+Grotesk:wght@500;700&display=swap" rel="stylesheet">')

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:'DM Sans',system-ui,sans-serif;background:#D9E3EA;color:#0C4A6E;padding:32px 32px 64px}
.sheet-head{max-width:1100px;margin:0 auto 24px}
.sheet-head h1{font-family:'Space Grotesk',sans-serif;font-weight:700;font-size:26px;letter-spacing:-.02em;color:#0C4A6E}
.sheet-head p{font-size:15px;color:#334155;margin-top:6px;max-width:860px;line-height:1.5}
.sheet-head .tag{display:inline-block;font-size:13px;font-weight:600;padding:3px 10px;border-radius:999px;background:#FFF4D6;color:#6B4A00;margin-top:10px;margin-right:6px}
.sheet-head .tag.ok{background:#E7F6EC;color:#14532D}
.sheet-head a{color:#0369A1}
.boards{display:flex;gap:40px;flex-wrap:wrap;justify-content:center;align-items:flex-start}
.board{display:flex;flex-direction:column;gap:10px;align-items:center}
.board-label{font-size:14px;font-weight:600;color:#334155}
.notes{max-width:1100px;margin:28px auto 0;font-size:14px;line-height:1.55;color:#334155}
.notes h2{font-family:'Space Grotesk',sans-serif;font-size:18px;margin:18px 0 6px;color:#0C4A6E}
.notes li{margin-left:20px}
.notes code{font-size:13px;background:#EEF3F6;padding:1px 5px;border-radius:4px}

/* phone */
.phone{width:412px;height:915px;border-radius:40px;overflow:hidden;position:relative;background:var(--bg);color:var(--ink);
  box-shadow:0 0 0 10px #1C2731,0 30px 60px -20px rgba(12,30,50,.55);font-variant-numeric:tabular-nums}
.phone.tablet{width:1280px;height:800px;border-radius:28px}
.phone.fold{width:720px;height:880px;border-radius:30px}
.scroll{position:absolute;left:0;right:0;top:0;bottom:0;overflow:hidden}
.status{height:36px;padding:0 24px;display:flex;align-items:center;justify-content:space-between;font-size:14px;font-weight:600;color:var(--ink);position:relative;z-index:5}
.status.on-fill{color:#fff}
.status svg{display:block}
.gesture{position:absolute;bottom:0;left:0;right:0;height:22px;display:flex;align-items:center;justify-content:center;z-index:20}
.gesture i{width:112px;height:4px;border-radius:4px;background:var(--ink);opacity:.55}
.pad{padding:0 24px}

/* type */
.t-hero{font-family:'Space Grotesk',sans-serif;font-weight:700;font-size:36px;line-height:40px;letter-spacing:-.03em;text-wrap:balance}
.t-display{font-family:'Space Grotesk',sans-serif;font-weight:700;font-size:30px;line-height:36px;letter-spacing:-.03em;text-wrap:balance}
.t-title{font-family:'Space Grotesk',sans-serif;font-weight:700;font-size:20px;line-height:26px;letter-spacing:-.01em}
.t-section{font-family:'Space Grotesk',sans-serif;font-weight:500;font-size:18px;line-height:24px}
.t-num{font-family:'Space Grotesk',sans-serif;font-weight:700;letter-spacing:-.02em;font-variant-numeric:tabular-nums}
.t-body{font-size:16px;line-height:24px}
.t-small{font-size:14px;line-height:20px}
.t-cap{font-size:13px;line-height:18px}
.score{display:inline-flex;align-items:baseline;gap:6px;white-space:nowrap}
.semi{font-weight:600}.med{font-weight:500}
.muted{color:var(--muted)}.accent{color:var(--accent)}.ink{color:var(--ink)}
.balance{text-wrap:balance}

/* surfaces */
.card{background:var(--surface);border-radius:20px;box-shadow:0 1px 2px rgba(12,74,110,.06),0 6px 16px -6px rgba(12,74,110,.14)}
.theme-dark .card{box-shadow:none;border:1px solid var(--line)}
.card.raised{background:var(--raised)}
.softbox{background:var(--soft);border-radius:16px}
.fill{background:linear-gradient(150deg,var(--grad-a),var(--grad-b));color:var(--on-primary)}
.fill .muted{color:var(--on-primary-soft)}
.glowcard{box-shadow:0 2px 4px rgba(3,105,161,.18),0 18px 32px -14px rgba(3,105,161,.55)}
.theme-dark .glowcard{box-shadow:0 16px 32px -16px rgba(0,0,0,.55)}
.divider{height:1px;background:var(--line)}

/* controls */
.btn{height:56px;border-radius:16px;display:flex;align-items:center;justify-content:center;gap:8px;font-size:16px;font-weight:600;width:100%;border:0}
.btn.primary{background:linear-gradient(150deg,var(--grad-a),var(--grad-b));color:var(--on-primary);box-shadow:0 8px 18px -10px rgba(3,105,161,.7)}
.theme-dark .btn.primary{box-shadow:none}
.btn.secondary{background:var(--surface);color:var(--accent);box-shadow:inset 0 0 0 1.5px var(--outline)}
.btn.onfill{background:#fff;color:#0369A1}
.btn.disabled{background:var(--disabled);color:var(--disabled-ink);box-shadow:none}
.btn.text{height:48px;width:auto;background:none;color:var(--accent);padding:0 4px;justify-content:flex-start}
.btn.danger{background:var(--surface);color:var(--danger);box-shadow:inset 0 0 0 1.5px var(--danger)}
.iconbtn{width:48px;height:48px;border-radius:24px;display:flex;align-items:center;justify-content:center;color:var(--ink)}
.iconbtn.onfill{color:#fff;background:rgba(255,255,255,.14)}
.chip{height:40px;margin:4px 0;border-radius:999px;display:inline-flex;align-items:center;gap:6px;padding:0 14px 0 10px;font-size:15px;font-weight:500;
  background:var(--surface);color:var(--ink);box-shadow:inset 0 0 0 1.5px var(--outline);white-space:nowrap}
.chip.on{background:linear-gradient(150deg,var(--grad-a),var(--grad-b));color:#fff;box-shadow:none}
.chip.green{background:var(--green-bg);color:var(--green-ink);box-shadow:none}
.chip.soft{background:var(--soft);color:var(--accent);box-shadow:none}
.chip.ghost{background:transparent;box-shadow:inset 0 0 0 1.5px var(--outline);border-style:dashed}
.chip svg{flex:none}
.chips{display:flex;flex-wrap:wrap;gap:0 8px}
.seg{display:flex;background:var(--soft);border-radius:14px;padding:4px;gap:2px}
.seg div{flex:1;height:48px;border-radius:11px;display:flex;flex-direction:column;align-items:center;justify-content:center;font-size:14px;font-weight:600;color:var(--ink)}
.seg div small{font-size:12px;font-weight:500;color:var(--muted)}
.seg div.on{background:var(--surface);box-shadow:0 1px 3px rgba(12,74,110,.15);color:var(--accent)}
.theme-dark .seg div.on{box-shadow:inset 0 0 0 1px var(--line)}
.search{height:52px;border-radius:16px;background:var(--surface);box-shadow:inset 0 0 0 1.5px var(--outline);display:flex;align-items:center;gap:10px;padding:0 16px;font-size:16px;color:var(--muted)}

/* nav */
.bnav{position:absolute;left:0;right:0;bottom:0;height:96px;padding-bottom:22px;background:var(--surface);display:flex;justify-content:space-around;align-items:center;z-index:10;
  box-shadow:0 -1px 0 var(--line)}
.bnav div{display:flex;flex-direction:column;align-items:center;gap:4px;font-size:13px;font-weight:600;color:var(--muted);width:96px}
.bnav div span.pill{width:64px;height:32px;border-radius:16px;display:flex;align-items:center;justify-content:center}
.bnav div.on{color:var(--accent)}
.bnav div.on span.pill{background:var(--soft)}

/* misc */
.row{display:flex;align-items:center}
.gap4{gap:4px}.gap6{gap:6px}.gap8{gap:8px}.gap12{gap:12px}.gap16{gap:16px}
.sp{flex:1}
.tag-chip{display:inline-flex;align-items:center;gap:6px;height:26px;padding:0 10px;border-radius:999px;background:var(--soft);color:var(--accent);font-size:13px;font-weight:600}
.snack{position:absolute;left:16px;right:16px;border-radius:14px;background:var(--banner);color:#fff;padding:14px 16px;display:flex;align-items:center;gap:12px;font-size:15px;z-index:12;
  box-shadow:0 10px 24px -12px rgba(0,0,0,.5)}
.snack b{color:#BAE6FD;font-weight:600;margin-left:auto}
.annot{position:absolute;z-index:30;font-size:12px;font-weight:600;line-height:16px;color:#5B3A00;background:#FFE7A8;border-radius:8px;padding:4px 8px;box-shadow:0 2px 6px rgba(0,0,0,.18);max-width:220px}
.annot.right{right:8px}
.track{height:6px;border-radius:3px;background:var(--track);position:relative}
"""


def page(title, intro, boards_html, notes_html="", tags=()):
    tag_html = "".join(f'<span class="tag{" ok" if t.startswith("ok:") else ""}">{esc(t[3:] if t.startswith("ok:") else t)}</span>' for t in tags)
    return f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{esc(title)} - PathFinder Draft 4</title>
{FONTS}
<style>{CSS}
.theme-light{{{_vars(LIGHT)}}}
.theme-dark{{{_vars(DARK)}}}
</style></head>
<body>
<div class="sheet-head"><p><a href="index.html">Draft 4 gallery</a></p><h1>{esc(title)}</h1><p>{intro}</p>{tag_html}</div>
<div class="boards">{boards_html}</div>
{f'<div class="notes">{notes_html}</div>' if notes_html else ''}
</body></html>"""


def phone(theme, inner, label=None, cls="", status_on_fill=False):
    lab = label or ("Light" if theme == "light" else "Dark")
    return (f'<div class="board"><div class="board-label">{esc(lab)}</div>'
            f'<div class="phone theme-{theme} {cls}"><div class="scroll">{status(on_fill=status_on_fill)}{inner}</div>'
            f'<div class="gesture"><i></i></div></div></div>')


def both(inner_fn, **kw):
    """Light and dark boards from one body function; inner_fn(theme) -> html."""
    return phone("light", inner_fn("light"), **kw) + phone("dark", inner_fn("dark"), **kw)


def status(on_fill=False):
    return (f'<div class="status{" on-fill" if on_fill else ""}"><span>10:24</span><span class="row gap8">'
            '<svg width="16" height="12" viewBox="0 0 16 12" fill="currentColor"><path d="M1 11h2V8H1zm4 0h2V6H5zm4 0h2V3H9zm4 0h2V0h-2z"/></svg>'
            '<svg width="22" height="12" viewBox="0 0 22 12" fill="none" stroke="currentColor" stroke-width="1.4"><rect x=".7" y=".7" width="18" height="10.6" rx="3"/>'
            '<rect x="2.5" y="2.5" width="12" height="7" rx="1.5" fill="currentColor" stroke="none"/><path d="M20.5 4v4"/></svg></span></div>')


# ---------------------------------------------------------------------------
# SVG: icons, stop shapes, routes
# ---------------------------------------------------------------------------
ICON_PATHS = {
    "web": '<rect x="3" y="4.5" width="18" height="15" rx="3"/><path d="M3 9h18"/><path d="M10 12.5 8 14.5l2 2M14 12.5l2 2-2 2"/>',
    "data": '<path d="M4 4v16h16"/><path d="m7.5 15.5 4-4.5 3 2.5 4.5-6"/><circle cx="19" cy="7.5" r="1.6" fill="currentColor" stroke="none"/>',
    "devops": '<path d="M7.2 18.5h9.6a3.9 3.9 0 0 0 .6-7.76A5.8 5.8 0 0 0 6.3 9.6a4.45 4.45 0 0 0 .9 8.9z"/><path d="M12 16v-4.5M9.8 13.4 12 11.2l2.2 2.2"/>',
    "mobile": '<rect x="6.5" y="2.5" width="11" height="19" rx="2.8"/><path d="M10.5 18h3"/><circle cx="12" cy="7" r="1.4" fill="currentColor" stroke="none"/>',
    "systems": '<rect x="7" y="7" width="10" height="10" rx="1.6"/><path d="M10 3.5V7M14 3.5V7M10 17v3.5M14 17v3.5M3.5 10H7M3.5 14H7M17 10h3.5M17 14h3.5"/><circle cx="12" cy="12" r="1.5" fill="currentColor" stroke="none"/>',
    "game": '<path d="M7.5 8h9a4 4 0 0 1 3.9 4.8l-.8 3.8a2.4 2.4 0 0 1-4.2 1.1L13.8 16h-3.6l-1.6 1.7a2.4 2.4 0 0 1-4.2-1.1l-.8-3.8A4 4 0 0 1 7.5 8z"/><path d="M8.3 10.8v3M6.8 12.3h3"/><circle cx="15.3" cy="11.6" r="1" fill="currentColor" stroke="none"/><circle cx="17.1" cy="13.6" r="1" fill="currentColor" stroke="none"/>',
}
UI_ICON = {
    "back": '<path d="M15 5l-7 7 7 7"/>',
    "close": '<path d="M6 6l12 12M18 6 6 18"/>',
    "search": '<circle cx="11" cy="11" r="6.5"/><path d="m16 16 4 4"/>',
    "chev": '<path d="m9 6 6 6-6 6"/>',
    "chevdown": '<path d="m6 9 6 6 6-6"/>',
    "plus": '<path d="M12 5v14M5 12h14"/>',
    "minus": '<path d="M5 12h14"/>',
    "check": '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
    "bookmark": '<path d="M7 4h10v16l-5-3.6L7 20z"/>',
    "bookmarkf": '<path d="M7 4h10v16l-5-3.6L7 20z" fill="currentColor"/>',
    "share": '<path d="M12 4v11M7.5 8.5 12 4l4.5 4.5M5 13v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5"/>',
    "info": '<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5"/><circle cx="12" cy="8" r=".6" fill="currentColor"/>',
    "route": '<circle cx="6" cy="18" r="2.2"/><circle cx="18" cy="6" r="2.2"/><path d="M8 18h5a3.5 3.5 0 0 0 0-7h-2a3.5 3.5 0 0 1 0-7h5"/>',
    "journey": '<path d="M4 19V5"/><path d="M4 19h16"/><path d="m7 15 4-5 3 3 5-6"/>',
    "person": '<circle cx="12" cy="8.5" r="3.8"/><path d="M4.5 20a7.5 7.5 0 0 1 15 0"/>',
    "lock": '<rect x="5" y="10.5" width="14" height="10" rx="2.5"/><path d="M8 10.5V8a4 4 0 0 1 8 0v2.5"/>',
    "phone": '<rect x="7" y="2.5" width="10" height="19" rx="2.5"/><path d="M11 18.5h2"/>',
    "trash": '<path d="M5 7h14M10 7V4.5h4V7M7 7l1 13h8l1-13"/>',
    "external": '<path d="M14 4h6v6M20 4l-8.5 8.5M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4"/>',
    "play": '<path d="M8 5.5v13l10-6.5z"/>',
    "broken": '<path d="M4 18h4.5M12.5 6H20"/><circle cx="4" cy="18" r="1.8"/><circle cx="20" cy="6" r="1.8"/><path d="M8.5 18c2.5 0 3-2.5 3.5-4M12.5 6c-2.5 0-3 2.5-3.5 4" stroke-dasharray="2 2.4"/>',
    "edit": '<path d="M4 20h4L19 9l-4-4L4 16z"/>',
    "compare": '<path d="M5 19V9a4 4 0 0 1 4-4h0M19 19V9a4 4 0 0 0-4-4h0"/><path d="M9 5h6"/>',
    "flag": '<path d="M6 21V4M6 4h10l-2 3.5L16 11H6"/>',
    "wifi_off": '<path d="M3 3l18 18M8.5 16.5a5 5 0 0 1 7 0M5 13a10 10 0 0 1 4-2.4M19 13a10 10 0 0 0-3.3-2.1M2 9.5A15 15 0 0 1 7 6.6M22 9.5a15 15 0 0 0-10-4"/><circle cx="12" cy="20" r="1" fill="currentColor"/>',
    "spark": '<path d="M12 3v4M12 17v4M3 12h4M17 12h4M6 6l2.5 2.5M15.5 15.5 18 18M6 18l2.5-2.5M15.5 8.5 18 6"/>',
    "download": '<path d="M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19h14"/>',
}


def icon(name, size=24, color="currentColor", sw=2, extra=""):
    paths = ICON_PATHS.get(name) or UI_ICON[name]
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{sw}" '
            f'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" {extra}>{paths}</svg>')


def fam_icon(key, size=24, sw=2):
    return icon(key, size, f"var(--l-{key})", sw)


def stop(shape, cx, cy, r, color, fill="var(--surface)", sw=3, glow=None):
    """One stop drawn in a family's shape. r is the radius of the equivalent circle."""
    st = f'style="fill:{fill};stroke:{color};stroke-width:{sw}"'
    g = ""
    if glow:
        g = f'<circle cx="{cx}" cy="{cy}" r="{r * 2.4:.1f}" style="fill:url(#{glow})"/>'
    if shape == "circle":
        s = f'<circle cx="{cx}" cy="{cy}" r="{r}" {st}/>'
    elif shape == "diamond":
        d = r * 1.28
        s = f'<path d="M{cx} {cy - d}L{cx + d} {cy}L{cx} {cy + d}L{cx - d} {cy}Z" {st} stroke-linejoin="round"/>'
    elif shape == "square":
        a = r * 0.9
        s = f'<rect x="{cx - a:.2f}" y="{cy - a:.2f}" width="{2 * a:.2f}" height="{2 * a:.2f}" rx="{r * 0.12:.2f}" {st}/>'
    elif shape == "capsule":
        w, h = r * 1.15, r * 2.1
        s = f'<rect x="{cx - w / 2 * 1:.2f}" y="{cy - h / 2:.2f}" width="{w:.2f}" height="{h:.2f}" rx="{w / 2:.2f}" {st}/>'
    elif shape == "hexagon":
        R = r * 1.1
        pts = " ".join(f"{cx + R * math.cos(math.radians(a)):.2f},{cy + R * math.sin(math.radians(a)):.2f}" for a in range(-90, 270, 60))
        s = f'<polygon points="{pts}" {st} stroke-linejoin="round"/>'
    elif shape == "triangle":
        R = r * 1.32
        pts = " ".join(f"{cx + R * math.cos(math.radians(a)):.2f},{cy + 0.18 * r + R * math.sin(math.radians(a)):.2f}" for a in (-90, 30, 150))
        s = f'<polygon points="{pts}" {st} stroke-linejoin="round"/>'
    else:
        raise ValueError(shape)
    return g + s


def fstop(key, cx, cy, r, filled=False, sw=3, glow=False, ring_fill="var(--surface)"):
    f = FAM[key]
    col = f"var(--l-{key})"
    return stop(f["shape"], cx, cy, r, col, col if filled else ring_fill, sw, f"glow-{key}" if glow else None)


def glow_defs():
    return "<defs>" + "".join(
        f'<radialGradient id="glow-{k}"><stop offset="0" style="stop-color:var(--l-{k});stop-opacity:.42"/>'
        f'<stop offset="1" style="stop-color:var(--l-{k});stop-opacity:0"/></radialGradient>' for k in FAM) + \
        '<radialGradient id="glow-you"><stop offset="0" style="stop-color:var(--accent);stop-opacity:.35"/><stop offset="1" style="stop-color:var(--accent);stop-opacity:0"/></radialGradient></defs>'


def cased(d, color, w, casing="var(--casing)", extra=""):
    """A route line with a casing under it, as printed transit maps do."""
    return (f'<path d="{d}" style="fill:none;stroke:{casing};stroke-width:{w + 4}" stroke-linecap="round" stroke-linejoin="round"/>'
            f'<path d="{d}" style="fill:none;stroke:{color};stroke-width:{w}" stroke-linecap="round" stroke-linejoin="round" {extra}/>')


def you(cx, cy, r=9, label=True, label_dy=24):
    s = (f'<circle cx="{cx}" cy="{cy}" r="{r * 2.6}" style="fill:url(#glow-you)"/>'
         f'<circle cx="{cx}" cy="{cy}" r="{r}" style="fill:var(--surface);stroke:var(--ink);stroke-width:3.5"/>'
         f'<circle cx="{cx}" cy="{cy}" r="{r * 0.42:.1f}" style="fill:var(--ink)"/>')
    if label:
        s += f'<text x="{cx}" y="{cy + label_dy}" text-anchor="middle" style="font:600 13px DM Sans,system-ui,sans-serif;fill:var(--ink)">You</text>'
    return s


def track_bar(key, pct, width=None, h=6, marker=True):
    """A bar drawn as a track segment that ends in the family's stop."""
    w = width or 100
    filled = max(pct, 2)
    return (f'<div class="track" style="height:{h}px;{"width:" + str(w) + "px" if width else ""}">'
            f'<div style="position:absolute;left:0;top:0;bottom:0;width:{filled}%;border-radius:{h}px;background:var(--l-{key})"></div>'
            + (f'<svg width="16" height="16" viewBox="0 0 16 16" style="position:absolute;top:{h / 2 - 8}px;left:calc({filled}% - 8px)" aria-hidden="true">{fstop(key, 8, 8, 4.6, False, 2.6)}</svg>' if marker else '')
            + '</div>')


def bnav(active):
    items = [("route", "Matches"), ("journey", "Journey"), ("person", "Profile")]
    out = '<div class="bnav">'
    for ic, lab in items:
        on = " on" if lab == active else ""
        out += f'<div class="{on.strip()}"><span class="pill">{icon(ic, 24)}</span>{lab}</div>'
    return out + "</div>"


def step_header(step, total, title, sub=None, back_label="Back"):
    xs = [24 + i * 34 for i in range(total)]
    dots = ""
    for i, x in enumerate(xs):
        if i > 0:
            col = "var(--accent)" if i <= step - 1 else "var(--route-light)"
            dots += f'<path d="M{xs[i - 1] + 7} 12H{x - 7}" style="stroke:{col};stroke-width:3" stroke-linecap="round"/>'
    for i, x in enumerate(xs):
        if i < step - 1:
            dots += f'<circle cx="{x}" cy="12" r="6" style="fill:var(--accent)"/>'
        elif i == step - 1:
            dots += f'<circle cx="{x}" cy="12" r="12" style="fill:url(#glow-you)"/><circle cx="{x}" cy="12" r="6.5" style="fill:var(--surface);stroke:var(--accent);stroke-width:3"/>'
        else:
            dots += f'<circle cx="{x}" cy="12" r="5.5" style="fill:var(--surface);stroke:var(--route-light);stroke-width:2.5"/>'
    w = xs[-1] + 24
    return (f'<div class="pad" style="padding-top:4px"><div class="row gap8" style="margin-left:-12px">'
            f'<div class="iconbtn" aria-label="{back_label}">{icon("back")}</div>'
            f'<svg width="{w}" height="24" viewBox="0 0 {w} 24">{glow_defs()}{dots}</svg>'
            f'<span class="t-small muted" style="margin-left:auto">Step {step} of {total}</span></div>'
            f'<div class="t-display" style="margin-top:14px">{title}</div>'
            + (f'<p class="t-body muted" style="margin-top:8px">{sub}</p>' if sub else '') + '</div>')
