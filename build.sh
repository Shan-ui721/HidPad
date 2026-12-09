#!/bin/bash
set -e
P=/sandbox/workspace/hidpad
SDK=/sandbox/workspace/.build/sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
OUT=/sandbox/workspace/output/HidPad蓝牙触控板_v1.0.apk

cd "$P"
rm -rf build && mkdir -p build/gen build/obj build/dex
if [ ! -f debug.jks ]; then
  keytool -genkeypair -keystore debug.jks -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

echo "[1/6] aapt2 compile"
$BT/aapt2 compile --dir res -o build/res.zip

echo "[2/6] aapt2 link"
$BT/aapt2 link -I "$AJAR" \
  --manifest AndroidManifest.xml \
  -o build/base.apk \
  --java build/gen \
  --min-sdk-version 28 --target-sdk-version 34 \
  --auto-add-overlay build/res.zip

echo "[3/6] javac"
javac --release 8 -g:none -encoding UTF-8 \
  -classpath "$AJAR" -d build/obj \
  $(find src -name '*.java') $(find build/gen -name 'R.java')

echo "[4/6] d8"
$BT/d8 --lib "$AJAR" --min-api 28 --output build/dex $(find build/obj -name '*.class' | tr '\n' ' ')

echo "[5/6] package"
cp build/base.apk build/unsigned.apk
cd build/dex && zip -q ../unsigned.apk classes.dex && cd "$P"
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk

echo "[6/6] sign"
$BT/apksigner sign --ks debug.jks --ks-pass pass:android --key-pass pass:android \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT" build/aligned.apk

$BT/apksigner verify --verbose "$OUT" 2>&1 | grep -E "Verified|Number of signers"
ls -lh "$OUT"
