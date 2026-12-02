#!/usr/bin/env python3
"""Builds the social-media images for ClockInfo (PNG via rsvg-convert):

  docs/img/social-landscape.png  1200 x 627  (link preview / LinkedIn landscape)
  docs/img/social-square.png     1080 x 1080 (feed)

Usage (from anywhere):  python3 tools/social-image/make_image.py [output-dir]
Requirements: Python 3, rsvg-convert (librsvg), and the JetBrains Mono font installed for
fontconfig, e.g.  mkdir -p ~/.fonts && cp res/font/jetbrains_mono.ttf ~/.fonts/

Chip colours: viridisLite::viridis(9, begin = 0.55) (computed once in R).
Font: JetBrains Mono (monospaced: every character is 0.6 em wide, so widths are exact).
Logos: logos/ (Simple Icons CC0 paths, Pi + Earendil official, Termux app artwork).
Easter egg: the clock shows pi - 03:14:15, week 9, moon day 26.5  ->  3.14159265
"""
import base64, os, re, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))           # tools/social-image -> repo root
OUT = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 else os.path.join(REPO, "docs", "img")
LOGOS = os.path.join(HERE, "logos")

BG, CARD, VALUE, SUB = "#10121C", "#1B1F32", "#F0F2FA", "#AAB2CD"
VIRIDIS9 = ["#1E9C89", "#24AA83", "#34B679", "#4DC26C", "#6BCD5A",
            "#8ED645", "#B3DD2C", "#D9E319", "#FDE725"]
FONT = "JetBrains Mono"
CLOCK, CLOCK_SUB = "03:14:15", "Week 9 · Moon day 26.5"     # 3.14159265


def data_uri(path):
    with open(path, "rb") as f:
        return "data:image/png;base64," + base64.b64encode(f.read()).decode()


MOON_STRIP = data_uri(os.path.join(REPO, "docs/img/moon-phases.png"))   # 1216 x 184
ICON = data_uri(os.path.join(REPO, "docs/img/icon.png"))


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;")


def text(x, y, s, size, weight=400, fill=VALUE, anchor="start", spacing=0):
    return (f'<text x="{x:.1f}" y="{y:.1f}" font-family="{FONT}" font-size="{size}" '
            f'font-weight="{weight}" fill="{fill}" text-anchor="{anchor}" '
            f'letter-spacing="{spacing}">{esc(s)}</text>')


# ------------------------------------------------------------------ logos
def simple_icon(slug, color):
    """Simple Icons file -> function drawing it into an s x s box."""
    d = re.search(r'<path d="([^"]+)"', open(os.path.join(LOGOS, slug + ".svg")).read()).group(1)
    return lambda x, y, s: (f'<svg x="{x}" y="{y}" width="{s}" height="{s}" viewBox="0 0 24 24">'
                            f'<path fill="{color}" d="{d}"/></svg>')


def svg_file(name, viewbox=None):
    """Multi-colour SVG file (keeps its own fills)."""
    src = open(os.path.join(LOGOS, name)).read()
    vb = viewbox or re.search(r'viewBox="([^"]+)"', src).group(1)
    inner = re.sub(r"(?s)^.*?<svg[^>]*>|</svg>\s*$", "", src)
    inner = re.sub(r"(?s)<defs>.*?</defs>", "", inner).replace('class="st0"', 'fill="#FFFFFF"')
    return lambda x, y, s: (f'<svg x="{x}" y="{y}" width="{s}" height="{s}" viewBox="{vb}" '
                            f'preserveAspectRatio="xMidYMid meet">{inner}</svg>')


def termux(x, y, s):   # Termux app icon foreground (">_"), from termux-app ic_foreground.xml
    return (f'<svg x="{x}" y="{y}" width="{s}" height="{s}" viewBox="30 30 48 48">'
            f'<path fill="#FFFFFF" d="M34,38h6l12,16l-12,16h-6l12,-16z"/>'
            f'<path fill="#FFFFFF" d="M56,66h18v4h-18z"/></svg>')


def moon(x, y, s):     # full moon from the app's own renderer (4th moon of the strip)
    return (f'<svg x="{x}" y="{y}" width="{s}" height="{s}" viewBox="528 12 160 160">'
            f'<clipPath id="moonclip"><circle cx="608" cy="92" r="79"/></clipPath>'
            f'<image width="1216" height="184" href="{MOON_STRIP}" clip-path="url(#moonclip)"/></svg>')


def mono_aa(x, y, s):  # "Aa" set in JetBrains Mono instead of the JetBrains company logo
    return text(x + s / 2, y + s * 0.8, "Aa", round(s * 0.72), 800, VALUE, "middle")


LOGO = {
    "claude": simple_icon("claude", "#D97757"),
    "anthropic": simple_icon("anthropic", "#FFFFFF"),
    "pi": svg_file("pi.svg", "140 140 520 520"),
    "earendil": svg_file("earendil.svg"),
    "termux": termux,
    "android": simple_icon("android", "#3DDC84"),
    "java": simple_icon("openjdk", "#FFFFFF"),
    "r": simple_icon("r", "#276DC3"),
    "moon": moon,
    "mono": mono_aa,
    "github": simple_icon("github", "#FFFFFF"),
}

CHIPS = [  # (label, logos) in reading order
    ("Claude Opus 5.5 · Anthropic", ["claude", "anthropic"]),
    ("Pi · Earendil", ["pi", "earendil"]),
    ("Termux", ["termux"]),
    ("Android SDK", ["android"]),
    ("Java", ["java"]),
    ("R · viridisLite", ["r"]),
    ("NASA LRO moon map", ["moon"]),
    ("JetBrains Mono", ["mono"]),
    ("GitHub", ["github"]),
]


# ------------------------------------------------------------------ chips
def chip_width(label, logos, size, logo):
    return 16 + len(logos) * (logo + 6) + 4 + round(len(label) * 0.6 * size) + 18


def chip(x, y, label, logos, color, size, logo, h):
    w = chip_width(label, logos, size, logo)
    out = [f'<rect x="{x:.1f}" y="{y}" width="{w}" height="{h}" rx="{h / 2}" fill="{CARD}" '
           f'stroke="{color}" stroke-width="2"/>']
    lx = x + 16
    for name in logos:
        out.append(LOGO[name](round(lx), round(y + (h - logo) / 2), logo))
        lx += logo + 6
    out.append(text(lx + 4, y + h / 2 + size * 0.36, label, size, 500))
    return "".join(out)


def chips(center_x, top, max_w, size=18, logo=24, h=44, gap=12, vgap=12):
    """Greedy line-wrapping of all chips, each row centred."""
    rows, row, row_w = [], [], 0
    for i, (label, logos) in enumerate(CHIPS):
        w = chip_width(label, logos, size, logo)
        if row and row_w + gap + w > max_w:
            rows.append(row); row, row_w = [], 0
        row_w += (gap if row else 0) + w
        row.append(i)
    rows.append(row)
    out, y = [], top
    for r in rows:
        total = sum(chip_width(*CHIPS[i], size, logo) for i in r) + gap * (len(r) - 1)
        x = center_x - total / 2
        for i in r:
            label, logos = CHIPS[i]
            out.append(chip(x, y, label, logos, VIRIDIS9[i], size, logo, h))
            x += chip_width(label, logos, size, logo) + gap
        y += h + vgap
    return "".join(out), y - vgap


def stars(points):
    return "".join(f'<circle cx="{x}" cy="{y}" r="{r}" fill="#FFFFFF" fill-opacity="{o}"/>'
                   for x, y, r, o in points)


def frame(w, h, body):
    grad = "".join(f'<stop offset="{i / 8:.3f}" stop-color="{c}"/>' for i, c in enumerate(VIRIDIS9))
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">'
            f'<defs><linearGradient id="viridis" x1="0" x2="1">{grad}</linearGradient></defs>'
            f'<rect width="{w}" height="{h}" fill="{BG}"/>{body}'
            f'<rect x="0" y="{h - 8}" width="{w}" height="8" fill="url(#viridis)"/></svg>')


# ------------------------------------------------------------------ layouts
def landscape():
    W, H = 1200, 627
    strip_w = 980; strip_h = strip_w * 184 / 1216
    chip_svg, chips_bottom = chips(W / 2, 410, 1100)
    body = (stars([(720, 40, 1.4, .25), (1150, 196, 1.2, .2), (30, 250, 1.2, .18), (90, 600, 1, .15)])
            + f'<image x="56" y="40" width="120" height="120" href="{ICON}"/>'
            + text(200, 98, "ClockInfo", 56, 700)
            + text(202, 132, "An Android app built entirely on a phone", 20, 400, SUB)
            + text(202, 159, "written by Claude Opus 5.5 in the Pi coding agent", 20, 500, VIRIDIS9[6])
            + text(1144, 112, CLOCK, 64, 250, VALUE, "end")
            + text(1144, 146, CLOCK_SUB, 18, 400, SUB, "end")
            + f'<image x="{(W - strip_w) / 2}" y="190" width="{strip_w}" height="{strip_h:.1f}" href="{MOON_STRIP}"/>'
            + text(W / 2, 396, "BUILT WITH", 14, 700, SUB, "middle", 3)
            + chip_svg
            + text(W / 2, max(chips_bottom + 40, 586), "github.com/pjt222/clockinfo-android", 19, 400, SUB, "middle"))
    return W, H, frame(W, H, body)


def square():
    W = H = 1080
    strip_w = 960; strip_h = strip_w * 184 / 1216
    chip_svg, chips_bottom = chips(W / 2, 760, 980, size=20, logo=26, h=48)
    body = (stars([(60, 300, 1.3, .2), (1020, 330, 1.2, .2), (980, 60, 1.4, .25), (120, 1000, 1, .15),
                   (540, 250, 1.0, .18)])
            + f'<image x="60" y="60" width="140" height="140" href="{ICON}"/>'
            + text(230, 128, "ClockInfo", 68, 700)
            + text(232, 168, "An Android app built entirely on a phone", 22, 400, SUB)
            + text(232, 198, "written by Claude Opus 5.5 in the Pi coding agent", 22, 500, VIRIDIS9[6])
            + text(W / 2, 400, CLOCK, 150, 250, VALUE, "middle")
            + text(W / 2, 450, CLOCK_SUB, 24, 400, SUB, "middle")
            + f'<image x="{(W - strip_w) / 2}" y="510" width="{strip_w}" height="{strip_h:.1f}" href="{MOON_STRIP}"/>'
            + text(W / 2, 740, "BUILT WITH", 16, 700, SUB, "middle", 3)
            + chip_svg
            + text(W / 2, max(chips_bottom + 60, 1030), "github.com/pjt222/clockinfo-android", 22, 400, SUB, "middle"))
    return W, H, frame(W, H, body)


os.makedirs(OUT, exist_ok=True)
for name, layout in [("social-landscape", landscape), ("social-square", square)]:
    w, h, svg = layout()
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False) as f:
        f.write(svg)
    png_path = os.path.join(OUT, name + ".png")
    try:
        subprocess.run(["rsvg-convert", "-w", str(w), "-h", str(h), f.name, "-o", png_path], check=True)
    finally:
        os.unlink(f.name)
    print("wrote", png_path)
