#!/data/data/com.termux/files/usr/bin/bash
# One-time setup of an on-device Android build toolchain in Termux.
set -euo pipefail

ANDROID_PLATFORM_ZIP="https://dl.google.com/android/repository/platform-35_r02.zip"
SDK_DIR="${ANDROID_SDK_DIR:-$HOME/android-sdk}"
PKGS="openjdk-17 aapt aapt2 d8 apksigner"

echo "[1/2] Installing build tools: $PKGS"
if ! pkg install -y $PKGS; then
  # Termux picks a random mirror; if it is mid-sync the index download fails.
  # Retry once against the official mirror without changing the saved config.
  echo "Mirror problem - retrying with the official Termux mirror (one-off)..."
  SRC="${TMPDIR:-/tmp}/termux-official.list"
  echo "deb https://packages-cf.termux.dev/apt/termux-main stable main" > "$SRC"
  O="-o Dir::Etc::sourcelist=$SRC -o Dir::Etc::sourceparts=-"
  apt $O update
  apt $O install -y $PKGS
fi

echo "[2/2] Fetching android.jar (API 35) from Google's SDK repository"
mkdir -p "$SDK_DIR"
if [ -f "$SDK_DIR/android.jar" ]; then
  echo "Already present: $SDK_DIR/android.jar"
else
  TMPZIP="$SDK_DIR/platform.zip"
  curl -fSL -o "$TMPZIP" "$ANDROID_PLATFORM_ZIP"
  unzip -jo "$TMPZIP" '*/android.jar' -d "$SDK_DIR" >/dev/null
  rm -f "$TMPZIP"
fi

echo "Done. Build the app with ./build.sh"
