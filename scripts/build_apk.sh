#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="$PROJECT_DIR/app/src/main"
BUILD_DIR="$HOME/.cache/UniversalIrStudio_build"
OUT_APK="$PROJECT_DIR/UniversalIrStudio.apk"

ANDROID_JAR="${ANDROID_JAR:-$HOME/.gemini/config/AIAgent/android.jar}"
JAVAC_BIN="${JAVAC_BIN:-$PREFIX/lib/jvm/java-17-openjdk/bin/javac}"
KEYTOOL_BIN="${KEYTOOL_BIN:-$PREFIX/lib/jvm/java-17-openjdk/bin/keytool}"
KEYSTORE="$BUILD_DIR/debug.keystore"

echo "[0/5] Building compressed offline IR packs (.json.gz)..."
python3 "$PROJECT_DIR/scripts/build_packs.py"

rm -rf "$BUILD_DIR/gen" "$BUILD_DIR/obj" "$BUILD_DIR/dex" "$BUILD_DIR/res.zip" "$BUILD_DIR/unsigned.apk"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/obj" "$BUILD_DIR/dex"

echo "[1/5] Compiling resources with aapt2..."
aapt2 compile --dir "$APP_DIR/res" -o "$BUILD_DIR/res.zip"

echo "[2/5] Linking resources, manifest, and compressed ir_packs..."
aapt2 link \
    -o "$BUILD_DIR/unsigned.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$APP_DIR/AndroidManifest.xml" \
    -A "$APP_DIR/assets" \
    --java "$BUILD_DIR/gen" \
    --min-sdk-version 21 \
    --target-sdk-version 34 \
    "$BUILD_DIR/res.zip"

echo "[3/5] Compiling Java sources..."
find "$APP_DIR/java" "$BUILD_DIR/gen" -name "*.java" > "$BUILD_DIR/sources.txt"
"$JAVAC_BIN" \
    --release 11 \
    -classpath "$ANDROID_JAR" \
    -d "$BUILD_DIR/obj" \
    @"$BUILD_DIR/sources.txt"

echo "[4/5] Converting bytecode to DEX with d8..."
d8 \
    --min-api 21 \
    --lib "$ANDROID_JAR" \
    --output "$BUILD_DIR/dex" \
    $(find "$BUILD_DIR/obj" -name "*.class")

echo "[5/5] Packaging and signing APK..."
python3 - "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/dex/classes.dex" <<'PY'
import sys, zipfile
apk_path, dex_path = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk_path, 'a', compression=zipfile.ZIP_DEFLATED) as zf:
    zf.write(dex_path, 'classes.dex')
PY

if [ ! -f "$KEYSTORE" ]; then
    "$KEYTOOL_BIN" -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass android \
        -alias androiddebugkey \
        -keypass android \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=UniversalIrStudio,O=Android,C=VN" >/dev/null 2>&1
fi

apksigner sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --out "$OUT_APK" \
    "$BUILD_DIR/unsigned.apk"

apksigner verify "$OUT_APK"
echo "BUILD SUCCESS: $OUT_APK"
ls -lh "$OUT_APK"
