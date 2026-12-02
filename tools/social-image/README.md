# Social images

`make_image.py` generates the images used to share ClockInfo (e.g. on LinkedIn):

| File | Size | Use |
|---|---|---|
| [`docs/img/social-landscape.png`](../../docs/img/social-landscape.png) | 1200 × 627 | Link preview, landscape post |
| [`docs/img/social-square.png`](../../docs/img/social-square.png) | 1080 × 1080 | Square feed post |

![Landscape social image](../../docs/img/social-landscape.png)

## Usage

```bash
# one-time: make the app's font available to the SVG renderer
mkdir -p ~/.fonts && cp res/font/jetbrains_mono.ttf ~/.fonts/

python3 tools/social-image/make_image.py            # -> docs/img/social-*.png
python3 tools/social-image/make_image.py /tmp/out   # or any other output directory
```

Requirements: Python 3 (standard library only) and `rsvg-convert` (librsvg;
Termux: `pkg install librsvg`). The images are built as SVG and rendered to PNG; the SVG is
only a temporary file.

## How it works

- **Layout:** plain SVG written by Python. JetBrains Mono is monospaced (every character is
  0.6 em wide), so text and chip widths are computed exactly; chips wrap into centred rows.
- **Colours:** chip outlines use `viridisLite::viridis(9, begin = 0.55)` (computed once in R,
  same scale as the app's accents), plus a viridis gradient bar at the bottom.
- **Images reused from the repo:** the app icon (`docs/img/icon.png`) and the moon phases
  rendered by the app (`docs/img/moon-phases.png`).
- **Text to edit:** `CHIPS` (labels + logos), `CLOCK` / `CLOCK_SUB`, title and subtitle in
  `landscape()` / `square()`.

## Logos – sources and terms

The logos are **not** covered by this repository's MIT license. They are trademarks of their
respective owners and are used only to name the technologies the project was built with.

| File | Shows | Source | Terms |
|---|---|---|---|
| `claude.svg` | Claude | [Simple Icons](https://simpleicons.org) 16.39.0 | SVG: CC0; trademark of Anthropic |
| `anthropic.svg` | Anthropic | Simple Icons 16.39.0 | SVG: CC0; trademark of Anthropic |
| `pi.svg` | Pi coding agent | [pi.dev/logo-auto.svg](https://pi.dev/logo-auto.svg) (official) | Trademark of Earendil |
| `earendil.svg` | Earendil | [earendil.com](https://earendil.com) emblem (official) | Trademark of Earendil |
| `android.svg` | Android robot | Simple Icons 16.39.0 | Reproduced from work created and shared by Google, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| `openjdk.svg` | OpenJDK | Simple Icons 16.39.0 | SVG: CC0; trademark of its owner |
| `r.svg` | R | Simple Icons 16.39.0 | R logo © The R Foundation, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| `github.svg` | GitHub | Simple Icons 16.39.0 | SVG: CC0; trademark of GitHub, used per [GitHub's logo guidelines](https://github.com/logos) (white on dark) |
| *(inline in script)* | Termux `>_` | `ic_foreground.xml` of [termux-app](https://github.com/termux/termux-app) | Termux app artwork |

Deliberately **not** used:

- **NASA insignia** – its use is restricted by NASA; the "NASA LRO moon map" chip shows a
  moon rendered by the app from NASA's (public-domain) lunar map instead.
- **JetBrains company logo** – it represents the company, not the font; the "JetBrains Mono"
  chip shows "Aa" set in JetBrains Mono instead.

**Credit line** to use when posting the images:

> Image credits: Android robot reproduced from work created and shared by Google (CC BY 3.0).
> R logo © The R Foundation (CC BY-SA 4.0). Logos are trademarks of their respective owners;
> moon rendered from NASA LRO data.
