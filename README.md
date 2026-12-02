<p align="center"><img src="docs/img/icon.png" width="128" alt="ClockInfo icon"></p>

# ClockInfo

A small, dependency-free Android app that shows, at a glance:

- **Time & date** – live, updated every second, date in the device language
- **Calendar week** – ISO 8601 week number (e.g. `KW 49 / 2026`)
- **Time zone** – zone ID, localized name, UTC offset, daylight-saving flag
- **Moon phase** – emoji, phase name, % illuminated, day of the lunar cycle
- **Location** – coordinates (decimal + degrees/minutes/seconds), altitude, accuracy, fix source and age, street address
- **Sun** – sunrise, sunset, day length, solar noon, civil twilight, countdown to next sunrise/sunset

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
| Size | ~20 KB |
| Permissions | Location (optional – everything else works without it) |
| Network | Only for the address lookup (via Android's built-in Geocoder) |

## Documentation

- **[docs/BUILD-ON-PHONE.md](docs/BUILD-ON-PHONE.md)** – how to set up the toolchain in Termux, build the APK and install it (including the Samsung *Auto Blocker* / Play Protect hurdles)
- **[docs/APP.md](docs/APP.md)** – what the app shows, how each value is calculated, accuracy notes, code structure

## Quick start (Termux on Android)

```bash
pkg install git
git clone https://github.com/pjt222/clockinfo-android.git ClockInfo
cd ClockInfo
./setup-termux.sh     # one-time: JDK, aapt2, d8, apksigner, android.jar
./build.sh            # -> ClockInfo.apk
cp ClockInfo.apk /storage/emulated/0/Download/   # needs `termux-setup-storage` once
```

Then open **My Files → Download → ClockInfo.apk** and tap *Install*.
See [docs/BUILD-ON-PHONE.md](docs/BUILD-ON-PHONE.md#4-install-the-apk) for details.

Prebuilt APKs are attached to the [Releases](../../releases) page.

## Project layout

```
AndroidManifest.xml                         app manifest (permissions, launcher activity)
res/values/strings.xml                      app name
res/drawable/ic_launcher_*.xml              icon layers (vector)
res/mipmap-anydpi-v26/ic_launcher.xml       adaptive launcher icon
src/com/example/clockinfo/MainActivity.java the entire app (UI built in code)
build.sh                                    build pipeline: aapt2 → javac → d8 → zipalign → apksigner
setup-termux.sh                             one-time toolchain installer for Termux
docs/                                       documentation (docs/img/icon.svg = icon source)
```

## License

MIT – see [LICENSE](LICENSE).
