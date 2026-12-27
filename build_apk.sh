#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="$PROJECT_DIR/app/src/main"
ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
OUT_DIR="$PROJECT_DIR/build"
APK_DIR="$PROJECT_DIR/dist"

rm -rf "$OUT_DIR" "$APK_DIR"
mkdir -p "$OUT_DIR/gen" "$OUT_DIR/classes" "$OUT_DIR/dex" "$OUT_DIR/res_compiled" "$APK_DIR"

echo "==> 1/6 Compiling resources with aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir "$APP_DIR/res" -o "$OUT_DIR/res_compiled.zip"

echo "==> 2/6 Linking resources & generating R.java..."
"$BUILD_TOOLS/aapt2" link \
  -o "$OUT_DIR/unsigned_base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$APP_DIR/AndroidManifest.xml" \
  --java "$OUT_DIR/gen" \
  --auto-add-overlay \
  "$OUT_DIR/res_compiled.zip"

echo "==> 3/6 Compiling Java sources..."
mapfile -t JAVA_FILES < <(find "$APP_DIR/java" "$OUT_DIR/gen" -name "*.java" | sort)
javac \
  -source 11 -target 11 \
  -encoding UTF-8 \
  -classpath "$ANDROID_JAR" \
  -d "$OUT_DIR/classes" \
  "${JAVA_FILES[@]}"

echo "==> 4/6 Converting bytecode to DEX with d8..."
mapfile -t CLASS_FILES < <(find "$OUT_DIR/classes" -name "*.class" | sort)
"$BUILD_TOOLS/d8" \
  --lib "$ANDROID_JAR" \
  --min-api 26 \
  --output "$OUT_DIR/dex" \
  "${CLASS_FILES[@]}"

echo "==> 5/6 Packaging classes.dex & zipaligning APK..."
cp "$OUT_DIR/unsigned_base.apk" "$OUT_DIR/unaligned.apk"
(
  python3 -c "
import zipfile
with zipfile.ZipFile('$OUT_DIR/unaligned.apk', 'a', compression=zipfile.ZIP_DEFLATED) as zf:
    zf.write('$OUT_DIR/dex/classes.dex', 'classes.dex')
"
)
"$BUILD_TOOLS/zipalign" -f -p 4 "$OUT_DIR/unaligned.apk" "$OUT_DIR/aligned.apk"

echo "==> 6/6 Signing APK..."
KEYSTORE="$PROJECT_DIR/pocketpup-debug.jks"
if [[ ! -f "$KEYSTORE" ]]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -alias pocketpup \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass pocketpup123 -keypass pocketpup123 \
    -dname "CN=Pocket Pup, O=Companion, C=US" >/dev/null 2>&1
fi

FINAL_APK="$APK_DIR/PocketPup.apk"
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias pocketpup \
  --ks-pass pass:pocketpup123 \
  --key-pass pass:pocketpup123 \
  --out "$FINAL_APK" \
  "$OUT_DIR/aligned.apk"

echo "==> Verifying APK signature & alignment..."
"$BUILD_TOOLS/zipalign" -c -p 4 "$FINAL_APK"
"$BUILD_TOOLS/apksigner" verify --verbose "$FINAL_APK" | head -n 12
"$BUILD_TOOLS/aapt2" dump badging "$FINAL_APK" | grep -E "package:|sdkVersion:|targetSdkVersion:|application-label:|uses-permission:|launchable-activity:"
ls -lh "$FINAL_APK"
