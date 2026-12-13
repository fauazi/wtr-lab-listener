#!/bin/bash
# Manual build for WTR-Lab Listener (no Gradle daemon needed).
# Requires: JDK 17, Android SDK platform android-34 + build-tools 34.0.0.
#
# Usage:
#   export JAVA_HOME=/path/to/jdk-17
#   export ANDROID_SDK=/path/to/android-sdk
#   export KEYSTORE=/path/to/debug.keystore   # your own debug keystore
#   ./build_apk.sh
#
# Create a debug keystore (password "android" is the Android debug default):
#   keytool -genkeypair -v -keystore debug.keystore -storepass android \
#     -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 \
#     -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
set -e

: "${JAVA_HOME:?Set JAVA_HOME to your JDK 17}"
: "${ANDROID_SDK:?Set ANDROID_SDK to your Android SDK}"
: "${KEYSTORE:?Set KEYSTORE to your debug keystore path}"
KS_PASS="${KS_PASS:-android}"

export PATH="$JAVA_HOME/bin:$ANDROID_SDK/build-tools/34.0.0:$PATH"
BT="$ANDROID_SDK/build-tools/34.0.0"
AJAR="$ANDROID_SDK/platforms/android-34/android.jar"
ROOT="$(cd "$(dirname "$0")" && pwd)"
BUILD="$ROOT/build/manual"
OUT="$ROOT/releases/wtr-lab-listener-v14.apk"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$ROOT/releases"
cd "$BUILD"

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o compiled.zip
echo "== aapt2 link =="
"$BT/aapt2" link -o app.unaligned.apk -I "$AJAR" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  --java gen compiled.zip

echo "== javac =="
javac --release 8 -encoding UTF-8 -cp "$AJAR" -d classes \
  "$ROOT/app/src/main/java/com/muse/wtrlab/MainActivity.java" \
  gen/com/muse/wtrlab/R.java

echo "== jar + d8 =="
jar cf classes.jar -C classes .
"$BT/d8" --lib "$AJAR" --output dex classes.jar

echo "== pack dex + asset into apk =="
python3 - "$BUILD/app.unaligned.apk" "$BUILD/dex/classes.dex" \
  "$ROOT/app/src/main/assets/adblock-compiled.txt" <<'EOF'
import sys, zipfile
apk, dex, asset = sys.argv[1], sys.argv[2], sys.argv[3]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
    z.write(asset, "assets/adblock-compiled.txt")
print("packed classes.dex + assets/adblock-compiled.txt")
EOF

echo "== zipalign + sign =="
"$BT/zipalign" -f 4 app.unaligned.apk app.aligned.apk
"$BT/apksigner" sign --ks "$KEYSTORE" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "$OUT" app.aligned.apk

echo "== verify =="
"$BT/apksigner" verify --verbose "$OUT"
"$BT/aapt2" dump badging "$OUT" | head -12
ls -l "$OUT"
echo BUILD DONE
