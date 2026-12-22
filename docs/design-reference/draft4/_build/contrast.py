"""Contrast and colour-blind checks for every Draft 4 pair the artboards use.

WCAG 2.2 contrast ratio. Colour blindness: Machado, Oliveira and Fernandes (2009) matrices at severity 1.0,
applied in linear sRGB, distance in CIELAB (D65) as delta E 1976, with CIEDE2000 alongside.
"""
import itertools
import math
from kit import LIGHT, DARK, FAMILIES

M = {
    "protanopia": [[0.152286, 1.052583, -0.204868], [0.114503, 0.786281, 0.099216], [-0.003882, -0.048116, 1.051998]],
    "deuteranopia": [[0.367322, 0.860646, -0.227968], [0.280085, 0.672501, 0.047413], [-0.011820, 0.042940, 0.968881]],
    "tritanopia": [[1.255528, -0.076749, -0.178779], [-0.078411, 0.930809, 0.147602], [0.004733, 0.691367, 0.303900]],
}


def rgb(h):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]


def lin(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def lum(h):
    r, g, b = [lin(c) for c in rgb(h)]
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def ratio(a, b):
    la, lb = lum(a), lum(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)


def lab(linrgb):
    r, g, b = [min(max(x, 0), 1) for x in linrgb]
    X = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
    Y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
    Z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b
    f = lambda t: t ** (1 / 3) if t > 216 / 24389 else (24389 / 27 * t + 16) / 116
    fx, fy, fz = f(X / 0.95047), f(Y), f(Z / 1.08883)
    return (116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))


def simulate(h, kind):
    l = [lin(c) for c in rgb(h)]
    if kind == "normal":
        return l
    m = M[kind]
    return [sum(m[i][j] * l[j] for j in range(3)) for i in range(3)]


def de2000(p, q):
    (l1, a1, b1), (l2, a2, b2) = p, q
    C1, C2 = math.hypot(a1, b1), math.hypot(a2, b2)
    Cb = (C1 + C2) / 2
    G = 0.5 * (1 - math.sqrt(Cb ** 7 / (Cb ** 7 + 25 ** 7)))
    a1p, a2p = (1 + G) * a1, (1 + G) * a2
    C1p, C2p = math.hypot(a1p, b1), math.hypot(a2p, b2)
    h1p, h2p = math.degrees(math.atan2(b1, a1p)) % 360, math.degrees(math.atan2(b2, a2p)) % 360
    dL, dC = l2 - l1, C2p - C1p
    dh = h2p - h1p
    if C1p * C2p == 0:
        dh = 0
    elif dh > 180:
        dh -= 360
    elif dh < -180:
        dh += 360
    dH = 2 * math.sqrt(C1p * C2p) * math.sin(math.radians(dh / 2))
    Lb, Cbp = (l1 + l2) / 2, (C1p + C2p) / 2
    if C1p * C2p == 0:
        hb = h1p + h2p
    elif abs(h1p - h2p) <= 180:
        hb = (h1p + h2p) / 2
    elif h1p + h2p < 360:
        hb = (h1p + h2p + 360) / 2
    else:
        hb = (h1p + h2p - 360) / 2
    T = (1 - 0.17 * math.cos(math.radians(hb - 30)) + 0.24 * math.cos(math.radians(2 * hb))
         + 0.32 * math.cos(math.radians(3 * hb + 6)) - 0.20 * math.cos(math.radians(4 * hb - 63)))
    dth = 30 * math.exp(-((hb - 275) / 25) ** 2)
    RC = 2 * math.sqrt(Cbp ** 7 / (Cbp ** 7 + 25 ** 7))
    SL = 1 + 0.015 * (Lb - 50) ** 2 / math.sqrt(20 + (Lb - 50) ** 2)
    SC, SH = 1 + 0.045 * Cbp, 1 + 0.015 * Cbp * T
    RT = -math.sin(math.radians(2 * dth)) * RC
    return math.sqrt((dL / SL) ** 2 + (dC / SC) ** 2 + (dH / SH) ** 2 + RT * (dC / SC) * (dH / SH))


SURFACES = ["bg", "surface", "raised", "soft"]
TEXT_PAIRS = (
    [(fg, bg) for fg in ("ink", "muted", "accent") for bg in SURFACES]
    + [(fg, bg) for fg in ("on_primary", "on_primary_soft", "on_primary_muted") for bg in ("grad_a", "grad_b", "primary")]
    + [("green_ink", "green_bg"), ("disabled_ink", "disabled"), ("on_primary", "banner"), ("#BAE6FD", "banner"),
       ("danger", "surface"), ("danger", "bg"), ("#0369A1", "#FFFFFF")]
)
LINE_PAIRS = (
    [("l_" + f[0], s) for f in FAMILIES for s in SURFACES]
    + [(fg, s) for fg in ("trunk", "outline", "accent", "green_icon") for s in SURFACES]
    + [("on_primary", "grad_a"), ("danger", "surface")]
)


def val(t, k):
    return k if k.startswith("#") else t[k]


def table(pairs, theme, t, floor):
    rows, worst = [], (99, None)
    for fg, bg in pairs:
        r = ratio(val(t, fg), val(t, bg))
        rows.append((fg, bg, val(t, fg), val(t, bg), r))
        if r < worst[0]:
            worst = (r, f"{fg} on {bg}")
    return rows, worst


def cvd(theme):
    pal = {f[1]: (f[3] if theme == "light" else f[4]) for f in FAMILIES}
    res = {}
    for kind in ["normal", "protanopia", "deuteranopia", "tritanopia"]:
        labs = {n: lab(simulate(h, kind)) for n, h in pal.items()}
        best = min(((math.dist(labs[a], labs[b]), de2000(labs[a], labs[b]), a, b)
                    for a, b in itertools.combinations(pal, 2)))
        res[kind] = best
    return res


def report_md():
    out = []
    summary = {}
    for theme, t in (("Light", LIGHT), ("Dark", DARK)):
        tr, tw = table(TEXT_PAIRS, theme, t, 4.5)
        lr, lw = table(LINE_PAIRS, theme, t, 3.0)
        summary[theme] = (tw, lw)
        out.append(f"#### {theme}: text (floor 4.5:1), lowest {tw[0]:.2f}:1 ({tw[1]})\n")
        out.append("| Text | On | Hex | Ratio |\n|---|---|---|---|")
        for fg, bg, a, b, r in tr:
            out.append(f"| {fg} | {bg} | {a} on {b} | {r:.2f}{'' if r >= 4.5 else ' FAIL'} |")
        out.append(f"\n#### {theme}: lines, stops and control outlines (floor 3:1), lowest {lw[0]:.2f}:1 ({lw[1]})\n")
        out.append("| Line | On | Hex | Ratio |\n|---|---|---|---|")
        for fg, bg, a, b, r in lr:
            out.append(f"| {fg} | {bg} | {a} on {b} | {r:.2f}{'' if r >= 3 else ' FAIL'} |")
        out.append("")
    cb = []
    worst_all = 99
    for theme in ("light", "dark"):
        res = cvd(theme)
        for kind, (d76, d00, a, b) in res.items():
            cb.append(f"| {theme.capitalize()} | {kind} | {a} and {b} | {d76:.1f} | {d00:.1f} |")
            if kind != "normal":
                worst_all = min(worst_all, d76)
    cbt = ("| Theme | Vision | Closest pair | Delta E 1976 | CIEDE2000 |\n|---|---|---|---|---|\n" + "\n".join(cb))
    return "\n".join(out), cbt, summary, worst_all


if __name__ == "__main__":
    md, cbt, summary, worst = report_md()
    print(cbt)
    print(summary, "worst simulated", round(worst, 1))
    fails = [l for l in md.splitlines() if "FAIL" in l]
    print("\n".join(fails) or "no failures")
