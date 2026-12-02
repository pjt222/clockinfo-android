# ClockInfo – app documentation

## Screen overview

The app is a single scrolling screen (dark theme) with these sections, refreshed every second:

| Section | Example | Notes |
|---|---|---|
| Time | `14:32:07` | 24-hour clock |
| Date | `Tuesday, December 1, 2026` (English) / `Dienstag, 1. Dezember 2026` (German) | Full date in the device language |
| Calendar week | `KW 49 / 2026` | ISO 8601 week + week-based year |
| Time zone | `Europe/Berlin` / `Central European Standard Time` (English) or `Mitteleuropäische Normalzeit` (German) / `UTC+01:00` | `(DST)` is added while daylight-saving time is active |
| Moon phase | 🌔 `Waxing Gibbous` · `78% illuminated · day 10.2 of 29.5` | |
| Location | `52.52000, 13.40500` · `52°31'12.0"N 13°24'18.0"E` · altitude · accuracy · source · age | Address below |
| Sun | `☀↑ 07:54  ☀↓ 15:56` · day length · solar noon · civil twilight · countdown | Needs location |

## Permissions & privacy

| Permission | Used for |
|---|---|
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Location and sun sections |

- Asked on first start. If denied, everything except Location and Sun still works.
- If only *approximate* location is granted (Android 12+), the position is intentionally
  blurred by Android by up to ~2–3 km. Enable *Use precise location* for exact values.
- Location is only requested **while the app is in the foreground** (updates stop in `onPause`).
- No data is stored or sent anywhere by the app. The only network use is the reverse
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
phase index  = round(age / 29.53 · 8) mod 8   → 🌑 🌒 🌓 🌔 🌕 🌖 🌗 🌘
```

Accuracy: the real lunar cycle varies by up to ~±0.7 days around the mean, so phase
boundaries (e.g. exact full moon) can be off by up to about a day. Good enough for a
glanceable display; not for astronomy.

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

Everything lives in [`MainActivity.java`](../src/com/example/clockinfo/MainActivity.java):

| Part | Methods |
|---|---|
| UI construction | `onCreate`, `text`, `label`, `spacer`, `dp` |
| 1-second refresh loop | `tick` (Runnable aligned to full seconds), `update` |
| Lifecycle | `onResume` (start tick + location), `onPause` (stop both) |
| Moon | `moonAge` |
| Location | `startLocation`, `onNewLocation`, `onRequestPermissionsResult`, `updateGeo`, `dms`, `formatAge` |
| Address | `reverseGeocode`, `postAddress`, `postAddressText` |
| Sun | `sunTimes`, `updateSun`, `fmtTime`, `fmtDur` |

## Version history

| Version | Changes |
|---|---|
| 1.0 | Time, date, calendar week, time zone, moon phase |
| 1.1 | Location: coordinates, altitude, accuracy, address |
| 1.2 | Fused location provider; sun section (sunrise/sunset, day length, solar noon, twilight) |
| 1.3 | App icon |

## Icon

Adaptive launcher icon made only of vector drawables (no PNGs needed, sharp at every size):

- `res/drawable/ic_launcher_background.xml` – deep indigo `#1A1F3A` with faint stars
- `res/drawable/ic_launcher_foreground.xml` – clock face (`#E8ECF8`) with a golden crescent moon (`#FFC857`) in front
- `res/mipmap-anydpi-v26/ic_launcher.xml` – combines both; the launcher applies its own shape mask
- `docs/img/icon.svg` – same design as SVG; `docs/img/icon.png` rendered with `rsvg-convert -w 512 icon.svg -o icon.png`

All elements stay inside the 66 dp safe zone, so nothing is clipped by circular or squircle masks.

## Ideas

- German / localized labels
- Moonrise / moonset, more accurate moon model
- Home-screen widget
- Light theme / theme following the system
