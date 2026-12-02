# Building and installing ClockInfo on the phone

This documents how ClockInfo was built **entirely on an Android phone** (Samsung, Android 16,
aarch64) using Termux – including the problems that came up and how they were solved.

## Contents

1. [Why no Gradle?](#1-why-no-gradle)
2. [Set up the toolchain](#2-set-up-the-toolchain)
3. [Build the APK](#3-build-the-apk)
4. [Install the APK](#4-install-the-apk)
5. [Updating the app](#5-updating-the-app)
6. [Troubleshooting](#6-troubleshooting)

---

## 1. Why no Gradle?

Gradle and the Android Gradle Plugin are heavy, download a lot and are not officially
supported on ARM Android hosts. The app instead uses the **raw SDK build tools**, which
Termux packages natively:

| Step | Tool | What it does |
|---|---|---|
| Resources | `aapt2 compile` / `aapt2 link` | Compiles `res/` and the manifest into a base APK, generates `R.java` |
| Java | `javac` (OpenJDK) | Compiles sources against `android.jar` |
| Dex | `d8` | Converts `.class` files to Android's `classes.dex` (incl. lambda desugaring) |
| Package | `aapt add` | Adds `classes.dex` to the APK |
| Align | `zipalign -p 4` | 4-byte aligns uncompressed entries (required for `resources.arsc` on Android 11+) |
| Sign | `apksigner` | Signs with APK Signature Scheme v2/v3 |

The UI is built in Java code (no XML layouts, no AndroidX), so `android.jar` is the only library needed.

## 2. Set up the toolchain

Requirements: [Termux](https://f-droid.org/packages/com.termux/) (F-Droid or GitHub build) and ~600 MB free space.

```bash
./setup-termux.sh
```

This script does two things:

### 2.1 Install packages

```bash
pkg install openjdk-17 aapt aapt2 d8 apksigner
```

`aapt` also provides `zipalign`. `keytool` comes with the JDK.

> **Problem encountered: broken mirror.** Termux chooses a random mirror. During setup the
> chosen mirror was mid-sync and apt failed with
> `File has unexpected size … Mirror sync in progress?`.
> The fix was a one-off install from the official mirror **without changing the saved
> mirror configuration**:
>
> ```bash
> echo "deb https://packages-cf.termux.dev/apt/termux-main stable main" > $TMPDIR/sources.list
> O="-o Dir::Etc::sourcelist=$TMPDIR/sources.list -o Dir::Etc::sourceparts=-"
> apt $O update && apt $O install openjdk-17 aapt aapt2 d8 apksigner
> ```
>
> `setup-termux.sh` does this fallback automatically. (Alternatively: `termux-change-repo`.)

### 2.2 Get `android.jar`

Termux does not package the Android platform API stubs. The script downloads Google's
official platform package and keeps only `android.jar` (~27 MB):

```bash
mkdir -p ~/android-sdk && cd ~/android-sdk
curl -LO https://dl.google.com/android/repository/platform-35_r02.zip
unzip -j platform-35_r02.zip '*/android.jar'
rm platform-35_r02.zip
```

Use a different location by setting `ANDROID_JAR=/path/to/android.jar` when running `build.sh`.

## 3. Build the APK

```bash
./build.sh
```

Output: `ClockInfo.apk` (~316 KB, mostly the moon map and the font). A build takes ~30–60 s on a phone.

On the first build a signing key `debug.keystore` is created (password `android`).
**Keep this file** – see [Updating](#5-updating-the-app). It is excluded from git on purpose.

Verify the result:

```bash
apksigner verify --print-certs ClockInfo.apk
zipalign -c -p 4 ClockInfo.apk && echo aligned
aapt dump badging ClockInfo.apk | head -3
```

## 4. Install the APK

Termux cannot install apps silently (no root / no ADB); Android always requires the
user to confirm. What worked reliably on a Samsung phone with Android 16:

### 4.1 Disable Samsung *Auto Blocker* (temporarily)

**Settings → Security and privacy → Auto Blocker** (*Einstellungen → Sicherheit und
Datenschutz → Automatische Blockierung*) → off.

> **Problem encountered: silent failure.** With Auto Blocker on, both `termux-open` and a
> direct intent to the package installer did **nothing at all** – no dialog, no error.
> Auto Blocker blocks all installs from sources other than Play Store / Galaxy Store.
> When disabled from the settings it re-enables itself automatically after 30 minutes;
> already-installed apps keep working.

### 4.2 Install via the file manager

Copy the APK to shared storage (run `termux-setup-storage` once to grant access):

```bash
cp ClockInfo.apk /storage/emulated/0/Download/
```

Then: **My Files (Eigene Dateien) → Download → ClockInfo.apk → Install**.

- On first use Android asks to allow *My Files* to "install unknown apps" – allow it.
- **Play Protect** warns about an *unknown developer* because the APK is signed with a
  self-made key that Google has never seen → *Install anyway* (*Trotzdem installieren*).

### 4.3 Alternative: install from Termux directly

```bash
termux-open ClockInfo.apk
```

Choose **Package installer** (*Paketinstallation*) in the chooser. This needs
*Settings → Apps → Termux → Install unknown apps* enabled. On the test device the file
manager route was the one that finally worked.

### 4.4 Verify the installation from Termux

```bash
pm path com.example.clockinfo                                   # installed?
aapt dump badging "$(pm path com.example.clockinfo | cut -d: -f2)" | head -1   # version
am start -n com.example.clockinfo/.MainActivity                 # launch it
```

## 5. Updating the app

1. Edit the code.
2. Increase `versionCode` (and `versionName`) in `AndroidManifest.xml`.
3. `./build.sh`
4. Install again as in [section 4](#4-install-the-apk) – it updates in place, settings and
   permissions are kept.

Updates **must be signed with the same `debug.keystore`**. If the key is lost, Android
refuses the update (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) and the old version must be
uninstalled first.

## 6. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `apt` fails with *Mirror sync in progress?* | Random mirror is syncing – see [2.1](#21-install-packages) or run `termux-change-repo` |
| `android.jar not found` | Run `./setup-termux.sh` or set `ANDROID_JAR` |
| Tapping install does nothing | Samsung Auto Blocker – see [4.1](#41-disable-samsung-auto-blocker-temporarily) |
| *App not installed* / *package conflicts* | Signed with a different key than the installed version → uninstall old version first |
| *Blocked by Play Protect* | Expected for self-signed apps → *More details → Install anyway* |
| Install fails on Android 11+ about `resources.arsc` | APK not aligned – `build.sh` handles this via `zipalign -p 4` |
| `pm`/`dumpsys` show nothing for the app | `pm path` works from Termux; `dumpsys` is restricted for normal apps |
