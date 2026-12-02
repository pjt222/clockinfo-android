#!/data/data/com.termux/files/usr/bin/bash
# Builds, aligns and signs ClockInfo.apk without Gradle.
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR="${ANDROID_JAR:-$HOME/android-sdk/android.jar}"
KEYSTORE="${KEYSTORE:-debug.keystore}"

[ -f "$ANDROID_JAR" ] || { echo "android.jar not found at $ANDROID_JAR - run ./setup-termux.sh"; exit 1; }
for t in aapt aapt2 javac d8 zipalign apksigner keytool; do
  command -v "$t" >/dev/null || { echo "Missing tool: $t - run ./setup-termux.sh"; exit 1; }
done

rm -rf build && mkdir -p build/gen build/classes build/dex

echo "[1/6] Compiling resources"
aapt2 compile --dir res -o build/res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  --java build/gen -o build/unsigned.apk build/res.zip

echo "[2/6] Compiling Java"
javac --release 11 -classpath "$ANDROID_JAR" -d build/classes \
  $(find src build/gen -name '*.java')

echo "[3/6] Dexing"
d8 --release --min-api 26 --lib "$ANDROID_JAR" --output build/dex \
  $(find build/classes -name '*.class')

echo "[4/6] Packaging"
cp build/dex/classes.dex build/
(cd build && aapt add unsigned.apk classes.dex >/dev/null)

echo "[5/6] Aligning"
zipalign -f -p 4 build/unsigned.apk build/aligned.apk

echo "[6/6] Signing"
if [ ! -f "$KEYSTORE" ]; then
  echo "Creating new signing key: $KEYSTORE"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android \
    -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Debug" >/dev/null 2>&1
fi
apksigner sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out ClockInfo.apk build/aligned.apk
rm -f ClockInfo.apk.idsig
apksigner verify ClockInfo.apk && echo "Built: $(pwd)/ClockInfo.apk"
