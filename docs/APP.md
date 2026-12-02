# ClockInfo – app documentation

## Screen layout

One **fullscreen** screen (status and navigation bars hidden – swipe from an edge to show them
briefly), dark theme, refreshed every second. **No scrolling:** the layout divides the screen
height by weights and every text auto-sizes to fit its box, so it adapts to any screen size.
The camera cutout is kept free.

```
Portrait                         Landscape
┌──────────────────────┐         ┌──────────────┬────────────────┐
│       13:49:29         │         │              │ [Week ] [Zone ]  │
│  Wednesday, 2 Dec 2026  │         │   13:49:29   │ [Moon ] [Sun  ]  │
│ [Week      ] [Zone    ] │         │  date        │ [Location     ]  │
│ [Moon      ] [Sun     ] │         └──────────────┴────────────────┘
│ [Location             ] │
└──────────────────────┘
```

| Card | Large | Small |
|---|---|---|
| Clock | `13:49:29` (monospaced, so the digits never jitter) | Full date in the device language |
| Calendar week | `49` | Week-based year · Monday–Sunday range (`30 Nov – 6 Dec`) |
| Time zone | `UTC+01:00` | Zone ID (`Europe/Berlin`) · abbreviation (`CET` / `MEZ`) · DST flag |
| Moon | Rendered moon + `45%` | Phase name · `Day 22.6 of 29.5` |
| Sunrise · Sunset | `↑07:54  ↓15:56` | Daylight · civil twilight · countdown to sunrise/sunset, or tomorrow's sunrise after dark |
| Location | Place name (`Berlin, Germany`) | Street · postcode · coordinates · accuracy · altitude · source and age of the fix |

In landscape the clock and date form a compact block, vertically centred in the left half
(the clock box height is derived from the width: 8 monospaced characters à 0.6 em).

## Typography and colours

**Font:** [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) everywhere – a
monospaced font designed for screens (clear `0`/`O`, `1`/`l`/`I`). It is bundled as one
**variable font** (`res/font/jetbrains_mono.ttf`); weights are set through its `wght` axis:

| Text | Weight |
|---|---|
| Clock | 250 (thin) |
| Details | 400 (regular) |
| Card values | 500 (medium) |
| Card titles | 700 (bold) |

License: SIL Open Font License 1.1 – [`licenses/JetBrainsMono-OFL.txt`](../licenses/JetBrainsMono-OFL.txt).

**Colours:** values are near-white (`#F0F2FA`), details grey-blue (`#AAB2CD`), cards dark
navy (`#1B1F32`) on `#10121C`. The card titles use the **viridis** colour map –
perceptually uniform and readable with common colour-vision deficiencies – as a gradient
in reading order:

| Card | viridis t | Colour | Contrast on card |
|---|---|---|---|
| Calendar week | 0.55 | `#1E9C89` | 4.8:1 |
| Time zone | 0.6625 | `#34B679` | 6.3:1 |
| Moon | 0.775 | `#6BCD5A` | 8.2:1 |
| Sun | 0.8875 | `#B3DD2C` | 10.3:1 |
| Location | 1.00 | `#FDE725` | 12.9:1 |

The five colours are evenly spaced and identical to R's
`viridisLite::viridis(5, begin = 0.55)`. They were computed once and are hard-coded in the
app; [`tools/viridis-colors.R`](../tools/viridis-colors.R) reproduces them, checks the
contrast and prints the Java constants (optional – needs R and `viridisLite`).

Only t ≥ 0.55 is used: the darker half of viridis (purple/blue) reaches at most 3.2:1 on the
dark cards, below the WCAG minimum of 4.5:1 for small text. Colour is decorative only –
every card is also identified by its title text.

## Clock and night mode

**Tap the clock** (or the date) to cycle through three display modes:

| Mode | Screen | Use |
|---|---|---|
| Normal | Turns off as usual | Everyday use |
| Clock mode | Stays on, normal brightness | Desk clock |
| Night mode | Stays on, dimmed to the minimum | Bedside clock |

- A short message confirms each mode (in the device language).
- The mode is remembered (`SharedPreferences`, key `display_mode`) and restored on the next start.
- **Burn-in protection:** in clock and night mode the whole layout shifts by a random
  amount of up to ±3 dp once a minute – invisible in practice, but static OLED content
  showing for hours can otherwise leave permanent ghost images.
- Dimming uses the window's own brightness (`WindowManager.LayoutParams.screenBrightness`),
  so it only applies while ClockInfo is in the foreground; the system brightness is untouched.
- "Screen stays on" uses `FLAG_KEEP_SCREEN_ON` – no extra permission needed.

Dimming is deliberately manual: an automatic "dim after sunset" variant was tried and
dropped in favour of choosing the mode by tapping.

## Languages

All texts are Android string resources, so the app follows the device language:

- `res/values/strings.xml` – English (default for every other language)
- `res/values-de/strings.xml` – German (`Kalenderwoche`, `Zeitzone`, `Mond`, `Sonne`, `Standort`, …)

Dates, month names, time-zone abbreviations and decimal separators are formatted with the
device locale. Another language = one more `res/values-xx/strings.xml`.

## Permissions & privacy

| Permission | Used for |
|---|---|
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Location and sun sections |

- Asked on first start. If denied, everything except Location and Sun still works.
  Tapping the Location card asks again – or opens the app's system settings if Android no
  longer shows the dialog ("don't ask again").
- If only *approximate* location is granted (Android 12+), the position is intentionally
  blurred by Android by up to ~2–3 km. Enable *Use precise location* for exact values.
- Location is only requested **while the app is in the foreground** (updates stop in `onPause`).
- No personal data is stored or sent anywhere by the app (the only stored value is the
  display mode, on the device). The only network use is the reverse
  address lookup through Android's system `Geocoder` (provided by Google Play services on most phones).
- No internet permission is declared.

## How the values are calculated

### Calendar week

`ZonedDateTime.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)` – ISO 8601: weeks start on Monday,
week 1 is the week containing the first Thursday of the year. The *week-based year* is shown
too, because e.g. 29 Dec 2025 belongs to week 1 of 2026.

### Time zone

The device's `ZoneId.systemDefault()`; the display name is localized via
`ZoneId.getDisplayName(TextStyle.FULL, locale)`; DST via `ZoneRules.isDaylightSavings()`.

### Moon phase

Simple mean-synodic-month model:

```
age  = (now − 2000-01-06 18:14 UTC) mod 29.530588853 days     # days since new moon
illumination = (1 − cos(2π · age / 29.530588853)) / 2
phase index  = round(age / 29.53 · 8) mod 8   → New Moon … Waning Crescent
```

Accuracy: the real lunar cycle varies by up to ~±0.7 days around the mean, so phase
boundaries (e.g. exact full moon) can be off by up to about a day. Good enough for a
glanceable display; not for astronomy.

### Moon rendering

![Moon phases as rendered by the app](img/moon-phases.png)

[`MoonView`](../src/com/example/clockinfo/MoonView.java) draws the moon as a sphere instead of
using a picture or emoji:

1. **Surface:** NASA's LRO colour map (`res/drawable-nodpi/moon_map.jpg`, 1024×512,
   equirectangular, centred on 0° longitude = the side facing Earth).
2. **Projection:** each pixel of the disc is a point on the sphere (orthographic view);
   its selenographic latitude/longitude picks the colour from the map.
3. **Lighting:** the sun direction follows the phase angle θ = 2π · age / synodic month
   (new moon = lit from behind, full moon = lit from the front, waxing = lit on the right).
   Brightness uses the **Lommel-Seeliger** law `2·μ₀/(μ₀+μ)` (μ₀ = cos incidence,
   μ = cos emission) – that is why a real full moon looks evenly bright instead of like a
   shaded ball. The terminator is softened slightly, and a faint **earthshine** keeps the
   dark side just visible.
4. **Hemisphere:** south of the equator (known from the location) the image is rotated
   180°, as the moon appears there.
5. **Cost:** ~20–40 ms per render; it is only re-rendered when the phase changes visibly
   (about every 30 minutes) or the size changes.

Not modelled: libration (the slight wobble that shows a bit more of the edge) and the
tilt of the terminator through the night.

Map credit: NASA's Scientific Visualization Studio, [CGI Moon Kit](https://svs.gsfc.nasa.gov/4720) – public domain.

### Location

Uses the platform `LocationManager` only (no Google Play services library):

- **Android 12+:** the **fused provider** (`LocationManager.FUSED_PROVIDER`) with
  `QUALITY_HIGH_ACCURACY`, 3 s interval – combines GPS, Wi-Fi and cell for fast, accurate fixes.
- **Always also:** raw `gps` and `network` providers as fallback.
- At start the last known positions are shown immediately (with their age).

Fix selection: a new fix replaces the current one if it is newer **and** either more
accurate or better than ±200 m – or if the current fix is more than 60 s old.

| Source | Needs | Typical accuracy |
|---|---|---|
| `gps` | Sky view, no network | ±3–10 m outdoors, poor indoors |
| `network` | Mobile data or Wi-Fi | ±20–50 m with Wi-Fi on, 100 m – km with cell only |
| `fused` | Best of both | Usually the best available |

Wi-Fi does not have to be *connected* – being switched on (or *Wi-Fi scanning* enabled)
is enough to improve indoor accuracy.

**Address:** `Geocoder.getFromLocation()` (asynchronous API on Android 13+, background
thread on older versions). Re-queried only after moving more than 100 m.

### Sun times

Implementation of the standard *sunrise equation* (as used by NOAA / Wikipedia),
computed locally – no network needed:

```
n      = days since 2000-01-01 (J2000)
J*     = n − longitude/360                          mean solar noon
M      = 357.5291 + 0.98560028·J*                   solar mean anomaly
C      = 1.9148·sin M + 0.02·sin 2M + 0.0003·sin 3M  equation of center
λ      = M + C + 180 + 102.9372                     ecliptic longitude
Jtransit = 2451545 + J* + 0.0053·sin M − 0.0069·sin 2λ   solar noon
sin δ  = sin λ · sin 23.4397°                       declination
cos ω₀ = (sin h₀ − sin φ·sin δ) / (cos φ·cos δ)     hour angle
rise/set = Jtransit ∓ ω₀/360
```

- `h₀ = −0.833°` for sunrise/sunset (refraction + solar disc), `−6°` for civil twilight.
- `cos ω₀ > 1` → polar night, `< −1` → midnight sun (shown as text).
- Times are shown in the device's time zone.

Verified against published tables (±1 min):

| Place | Date | Calculated rise / set |
|---|---|---|
| Berlin | 2026-12-01 | 07:54 / 15:56 |
| Berlin | 2026-06-21 | 04:43 / 21:33 |
| New York | 2026-12-01 | 07:00 / 16:29 |
| Sydney | 2026-12-01 | 05:37 / 19:50 |
| Tromsø | 2026-12-21 | polar night |

## Code structure

[`MainActivity.java`](../src/com/example/clockinfo/MainActivity.java):

| Part | Methods |
|---|---|
| Layout (built in code) | `onCreate`, `row`, `card`, `cardValue`, `cardSub`, `autoText`, `dp` |
| Fullscreen | `enterFullscreen`, `onWindowFocusChanged`, window-insets listener (camera cutout) |
| 1-second refresh loop | `tick` (aligned to full seconds), `update`, `set` (only changes text when it differs) |
| Lifecycle | `onResume` (start tick + location), `onPause` (stop both) |
| Moon | `moonAge` |
| Location | `startLocation`, `onNewLocation`, `onRequestPermissionsResult`, `onLocationCardTapped`, `updateLocationAndSun`, `coordText`, `formatAge` |
| Address | `reverseGeocode`, `postAddress` |
| Sun | `sunTimes`, `updateSun`, `fmtTime`, `fmtDur` |
| Clock / night mode | `setDisplayMode`, `updateClockMode` (burn-in shift) |

[`MoonView.java`](../src/com/example/clockinfo/MoonView.java): `setPhase`, `onMeasure` (square),
`onDraw`, `render` (see [Moon rendering](#moon-rendering)).

## Version history

| Version | Changes |
|---|---|
| 1.0 | Time, date, calendar week, time zone, moon phase |
| 1.1 | Location: coordinates, altitude, accuracy, address |
| 1.2 | Fused location provider; sun section (sunrise/sunset, day length, solar noon, twilight) |
| 1.3 | App icon |
| 1.4 | UX/UI redesign: fullscreen, everything on one screen (cards, auto-sizing text), landscape layout; realistic rendered moon; English + German; week range, tomorrow's sunrise, tap-to-allow location |
| 1.5 | Monospaced font (JetBrains Mono); viridis card titles; landscape clock vertically centred; countdowns under an hour shown as `24 min` |
| 1.6 | Tap the clock: normal → clock mode → night mode, with burn-in protection; icon in viridis (yellow moon, viridis hour ticks) |
| 1.6.1 | Viridis colours taken exactly from matplotlib's table (were off by up to 4/255); complete viridis credit |
| 1.6.2 | Viridis accents evenly spaced, identical to R's `viridisLite::viridis(5, begin = 0.55)`; `tools/viridis-colors.R` |

## Icon

Adaptive launcher icon made only of vector drawables (no PNGs needed, sharp at every size):

- `res/drawable/ic_launcher_background.xml` – deep indigo `#1A1F3A` with faint stars
- `res/drawable/ic_launcher_foreground.xml` – clock face (`#E8ECF8`) with a crescent moon in
  viridis yellow (`#FDE725`) in front; the four hour ticks use the same viridis steps as the card
  titles, clockwise from 12: `#1E9C89`, `#34B679`, `#6BCD5A`, `#B3DD2C`
- `res/mipmap-anydpi-v26/ic_launcher.xml` – combines both; the launcher applies its own shape mask
- `docs/img/icon.svg` – same design as SVG; `docs/img/icon.png` rendered with `rsvg-convert -w 512 icon.svg -o icon.png`

All elements stay inside the 66 dp safe zone, so nothing is clipped by circular or squircle masks.

## Ideas

- Moonrise / moonset, more accurate moon model (libration, terminator tilt)
- Home-screen widget
- Light theme / theme following the system
