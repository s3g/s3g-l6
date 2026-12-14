#!/bin/zsh
set -euo pipefail

APP_DIR="${0:A:h:h}"
BUILD_DIR="$APP_DIR/build"
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
BUILD_TOOLS="$SDK_ROOT/build-tools/34.0.0"
ANDROID_JAR="$SDK_ROOT/platforms/android-34/android.jar"

if [[ -z "${JAVA_HOME:-}" ]]; then
    if [[ -x /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home/bin/javac ]]; then
        export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
    fi
fi

for tool in aapt2 d8 zipalign apksigner; do
    if [[ ! -x "$BUILD_TOOLS/$tool" ]]; then
        print -u2 "Missing Android build tool: $BUILD_TOOLS/$tool"
        exit 1
    fi
done
if [[ ! -f "$ANDROID_JAR" ]]; then
    print -u2 "Missing Android platform: $ANDROID_JAR"
    exit 1
fi
if ! command -v javac >/dev/null 2>&1; then
    print -u2 "JDK 17 javac is required"
    exit 1
fi

mkdir -p "$BUILD_DIR"
STAGING="$(mktemp -d "$BUILD_DIR/staging.XXXXXXXX")"
trap 'rm -r -- "$STAGING"' EXIT
mkdir -p "$STAGING/classes" "$STAGING/dex" "$STAGING/assets/licenses"
cp "$APP_DIR/LICENSE" "$STAGING/assets/licenses/L6-CONTROLLER-BSD-3-Clause.txt"

sources=("$APP_DIR"/src/com/s3g/l6controller/*.java)
javac --release 8 -encoding UTF-8 -classpath "$ANDROID_JAR" \
    -d "$STAGING/classes" "${sources[@]}"
jar cf "$STAGING/classes.jar" -C "$STAGING/classes" .
"$BUILD_TOOLS/d8" --min-api 23 --lib "$ANDROID_JAR" \
    --output "$STAGING/dex" "$STAGING/classes.jar"

"$BUILD_TOOLS/aapt2" compile --dir "$APP_DIR/res" -o "$STAGING/resources.zip"
"$BUILD_TOOLS/aapt2" link \
    -R "$STAGING/resources.zip" \
    --manifest "$APP_DIR/AndroidManifest.xml" \
    -A "$STAGING/assets" \
    -I "$ANDROID_JAR" \
    --min-sdk-version 23 \
    --target-sdk-version 34 \
    --version-code 12 \
    --version-name 0.9.1 \
    -o "$STAGING/base.apk"

cp "$STAGING/base.apk" "$STAGING/with-dex.apk"
zip -q -j "$STAGING/with-dex.apk" "$STAGING/dex/classes.dex"
"$BUILD_TOOLS/zipalign" -f -p 4 \
    "$STAGING/with-dex.apk" "$STAGING/aligned.apk"

KEYSTORE="$APP_DIR/.debug/debug.keystore"
if [[ ! -f "$KEYSTORE" ]]; then
    mkdir -p "$APP_DIR/.debug"
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass android \
        -alias androiddebugkey \
        -keypass android \
        -dname "CN=Android Debug,O=s3g,C=US" \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000
fi

APK="$BUILD_DIR/s3g-l6-controller.apk"
"$BUILD_TOOLS/apksigner" sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --out "$APK" "$STAGING/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$APK"
"$BUILD_TOOLS/zipalign" -c -p 4 "$APK"
(cd "$BUILD_DIR" && shasum -a 256 s3g-l6-controller.apk > s3g-l6-controller.apk.sha256)
print "Built $APK"
