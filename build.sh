#!/bin/bash
set -e

PROJECT="$(cd "$(dirname "$0")" && pwd)"
ANDROID_JAR="$HOME/android-sdk/android.jar"
KOTLIN_HOME="/data/data/com.termux/files/usr/opt/kotlin"
KOTLIN_STDLIB="$KOTLIN_HOME/lib/kotlin-stdlib.jar"
USE_KOTLIN=false
BUILD="$PROJECT/build"
GEN="$BUILD/gen"
OBJ="$BUILD/obj"
APK_DIR="$BUILD/apk"
COMPILED="$BUILD/compiled_res"
PACKAGE="com.example.watermarker.pro"
DEX="$BUILD/classes.dex"
OUTPUT="$APK_DIR/app.apk"
SRC="$PROJECT/src/${PACKAGE//.//}"

if [ ! -f "$ANDROID_JAR" ]; then
    echo "ERROR: android.jar not found"
    exit 1
fi

echo "=== Cleaning ==="
rm -rf "$BUILD"
mkdir -p "$GEN" "$OBJ" "$APK_DIR" "$COMPILED"

echo "=== 1/5 Compile resources ==="
aapt2 compile --dir "$PROJECT/res" -o "$COMPILED/"

echo "=== 2/5 Link resources ==="
aapt2 link -I "$ANDROID_JAR" --manifest "$PROJECT/AndroidManifest.xml" \
    --java "$GEN" -o "$APK_DIR/app-unaligned.apk" "$COMPILED"/*.flat

echo "=== 3/6 Compile R.java ==="
javac -source 1.8 -target 1.8 -classpath "$ANDROID_JAR" -d "$OBJ" \
    "$GEN/${PACKAGE//.//}/R.java"

echo "=== 4/6 Compile Java ==="
javac -source 1.8 -target 1.8 -classpath "$ANDROID_JAR:$OBJ" -d "$OBJ" \
    "$SRC/MainActivity.java" \
    "$SRC/WatermarkEngine.java"

echo "=== 5/6 DEX ==="
cd "$OBJ"
dx --dex --no-strict --min-sdk-version=26 --output="$DEX" $(find . -name "*.class")
cd "$PROJECT"

echo "=== 6/8 Package ==="
cp "$APK_DIR/app-unaligned.apk" "$OUTPUT"
(cd "$BUILD" && zip -j "$OUTPUT" classes.dex)

echo "=== 7/8 Align ==="
python3 "$PROJECT/align.py" "$OUTPUT" 2>&1

echo "=== 8/8 Sign ==="
KEYSTORE="$HOME/.debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -keystore "$KEYSTORE" -alias debug \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass android -keypass android \
        -dname "CN=Debug, OU=Debug, O=Debug, L=Debug, ST=Debug, C=US"
fi
apksigner sign --ks "$KEYSTORE" --ks-key-alias debug \
    --ks-pass pass:android --key-pass pass:android "$OUTPUT"

echo ""
apksigner verify "$OUTPUT" && echo "✓ Signed & verified"
ls -lh "$OUTPUT"
echo ""
echo "Install: cp $OUTPUT ~/storage/shared/ && termux-open ~/storage/shared/app.apk"
