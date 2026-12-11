#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Library/Android/sdk" ]; then
  export ANDROID_HOME="$HOME/Library/Android/sdk"
fi
export PATH="${JAVA_HOME:+${JAVA_HOME}/bin:}${ANDROID_HOME}/platform-tools:${PATH}"

KEYSTORE="app/wannamia-store-release.keystore"
if [ -n "${WANNAMIA_KEYSTORE_PASSWORD:-}" ] && [ ! -f "$KEYSTORE" ]; then
  echo "Generating Wannamia Store release signing keystore..."
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass "${WANNAMIA_KEYSTORE_PASSWORD}" \
    -alias "${WANNAMIA_KEY_ALIAS:-wannamia-store}" \
    -keypass "${WANNAMIA_KEY_PASSWORD:-${WANNAMIA_KEYSTORE_PASSWORD}}" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "${WANNAMIA_CERT_DNAME:-CN=Wannamia Store, OU=Wannamia OS, O=Wannlabs, C=CA}"
fi

VERSION_NAME="1.1.0"

echo "==> Running Wannamia Store unit tests (directDebug & fdroidDebug)..."
./gradlew testDirectDebugUnitTest testFdroidDebugUnitTest --no-daemon

echo "==> Building direct & F-Droid release APKs..."
./gradlew assembleDirectRelease assembleFdroidRelease --no-daemon

if [ -f "$ROOT/app/build/outputs/apk/direct/release/app-direct-release.apk" ]; then
  DIRECT_SRC="$ROOT/app/build/outputs/apk/direct/release/app-direct-release.apk"
else
  DIRECT_SRC="$ROOT/app/build/outputs/apk/direct/release/app-direct-release-unsigned.apk"
fi
if [ -f "$ROOT/app/build/outputs/apk/fdroid/release/app-fdroid-release.apk" ]; then
  FDROID_SRC="$ROOT/app/build/outputs/apk/fdroid/release/app-fdroid-release.apk"
else
  FDROID_SRC="$ROOT/app/build/outputs/apk/fdroid/release/app-fdroid-release-unsigned.apk"
fi

mkdir -p "$ROOT/releases"
cp "$DIRECT_SRC" "$ROOT/releases/Wannamia-Store-${VERSION_NAME}.apk"
cp "$DIRECT_SRC" "$ROOT/releases/Wannamia-Store-latest.apk"
cp "$FDROID_SRC" "$ROOT/releases/Wannamia-Store-${VERSION_NAME}-fdroid.apk"
cp "$FDROID_SRC" "$ROOT/releases/Wannamia-Store-fdroid-latest.apk"
echo "Built Wannamia Store APKs:"
ls -lh "$ROOT/releases/Wannamia-Store-${VERSION_NAME}.apk" "$ROOT/releases/Wannamia-Store-${VERSION_NAME}-fdroid.apk"
shasum -a 256 "$ROOT/releases/Wannamia-Store-${VERSION_NAME}.apk" "$ROOT/releases/Wannamia-Store-${VERSION_NAME}-fdroid.apk"
