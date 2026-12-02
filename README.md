<p align="center"><img src="docs/img/icon.png" width="128" alt="ClockInfo icon"></p>

# ClockInfo

A small, dependency-free Android app that shows everything at a glance – **fullscreen, on one
screen, no scrolling**:

- **Time & date** – large live clock, date in the device language
- **Calendar week** – ISO 8601 week number with year and Monday–Sunday range
- **Time zone** – UTC offset, zone ID, abbreviation, daylight-saving flag
- **Moon** – a **realistic rendered moon** (NASA lunar map, lit for the current phase), % illuminated, phase name, day of the cycle
- **Sun** – sunrise and sunset, daylight, civil twilight, countdown, tomorrow's sunrise after dark
- **Location** – place name, street, coordinates, accuracy, altitude, fix source and age
- **Desk & bedside clock** – tap the clock to cycle *normal → clock mode* (screen stays on)
  *→ night mode* (screen stays on, dimmed), with OLED burn-in protection

English and German (follows the device language). Portrait and landscape. Calm, monospaced
typography (JetBrains Mono) and colour-blind-friendly **viridis** accents.

<p align="center"><img src="docs/img/moon-phases.png" alt="Moon phases as rendered by the app"></p>

The whole app was **written, built, signed and installed on the phone itself**, inside
[Termux](https://termux.dev) – no PC, no Android Studio, no Gradle.

> 🤖 **Built by AI:** the code, icon, build scripts and documentation were created by
> **Claude Opus 5.5** ([Anthropic](https://www.anthropic.com)), running in the
> **[Pi coding agent](https://www.npmjs.com/package/@earendil-works/pi-coding-agent)** in Termux on a Samsung phone,
> from a single prompt: *"Can you build an Android app and deploy it locally on this phone?"*
> The human provided the feature ideas, tested the app on the device and confirmed the installs.

| | |
|---|---|
| Package | `com.example.clockinfo` |
| Min. Android | 8.0 (API 26) |
| Target | Android 15 (API 35) – tested on Android 16 (Samsung) |
| Size | ~316 KB (moon map 139 KB, font 300 KB – compressed in the APK) |
| Languages | English, German |
| Permissions | Location (optional – everything else works without it) |
| Network | Only for the address lookup (via Android's built-in Geocoder) |

## Documentation

- **[docs/BUILD-ON-PHONE.md](docs/BUILD-ON-PHONE.md)** – how to set up the toolchain in Termux, build the APK and install it (including the Samsung *Auto Blocker* / Play Protect hurdles)
- **[docs/APP.md](docs/APP.md)** – screen layout, how each value is calculated, the moon renderer, accuracy notes, code structure, version history

## Quick start

**Just install:** download the APK from the [Releases](../../releases) page, open it and allow the
install (Samsung: temporarily switch off *Auto Blocker* first – see the
[install guide](docs/BUILD-ON-PHONE.md#4-install-the-apk)).

**Build it yourself on the phone (Termux):**

```bash
pkg install git
git clone https://github.com/pjt222/clockinfo-android.git ClockInfo
cd ClockInfo
./setup-termux.sh     # one-time: JDK, aapt2, d8, apksigner, android.jar
./build.sh            # -> ClockInfo.apk
cp ClockInfo.apk /storage/emulated/0/Download/   # needs `termux-setup-storage` once
```

Then open **My Files → Download → ClockInfo.apk** and tap *Install*.

## Project layout

```
AndroidManifest.xml                          app manifest (permissions, launcher activity)
src/com/example/clockinfo/MainActivity.java  UI (built in code), clock, week, zone, sun, location
src/com/example/clockinfo/MoonView.java      realistic moon renderer
res/values/strings.xml                       English texts (default)
res/values-de/strings.xml                    German texts
res/drawable-nodpi/moon_map.jpg              NASA lunar colour map (1024×512)
res/font/jetbrains_mono.ttf                  JetBrains Mono variable font (all weights in one file)
res/drawable/ic_launcher_*.xml               icon layers (vector)
res/mipmap-anydpi-v26/ic_launcher.xml        adaptive launcher icon
build.sh                                     build pipeline: aapt2 → javac → d8 → zipalign → apksigner
setup-termux.sh                              one-time toolchain installer for Termux
tools/viridis-colors.R                       optional: reproduces the viridis accent colours in R
licenses/JetBrainsMono-OFL.txt               font license (SIL Open Font License 1.1)
docs/                                        documentation and images (docs/img/icon.svg = icon source)
```

## Credits

- Moon surface map: **NASA's Scientific Visualization Studio**, [CGI Moon Kit](https://svs.gsfc.nasa.gov/4720)
  (Lunar Reconnaissance Orbiter Camera colour map) – public domain.
- Font: **[JetBrains Mono](https://github.com/JetBrains/JetBrainsMono)** – SIL Open Font License 1.1
  ([licenses/JetBrainsMono-OFL.txt](licenses/JetBrainsMono-OFL.txt)).
- Colours: **viridis** colour map by Nathaniel J. Smith, Stéfan van der Walt and Eric Firing,
  created for [matplotlib](https://matplotlib.org) ([BIDS/colormap](https://github.com/BIDS/colormap)) –
  CC0 / public domain. The app's five accents equal R's `viridisLite::viridis(5, begin = 0.55)`
  ([viridis / viridisLite](https://sjmgarnier.github.io/viridis/) by Simon Garnier et al.), see
  [tools/viridis-colors.R](tools/viridis-colors.R).

## License

MIT – see [LICENSE](LICENSE). Not covered by the MIT license: the NASA moon map (public domain)
and the JetBrains Mono font (SIL OFL 1.1).
