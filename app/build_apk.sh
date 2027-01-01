#!/usr/bin/env bash
# Build Aura TV without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
#
# The Java package is fixed (io.github.aura.tvlauncher) while the Android
# applicationId is supplied at build time, so the same sources can produce
# either the public release build or a drop-in replacement for an existing
# install (which must keep its original applicationId to stay updatable).
#
# Usage:
#   ./build_apk.sh                                  # default applicationId
#   APP_ID=com.example.aura ./build_apk.sh          # custom applicationId
#   OUT_NAME=AuraTV-custom ./build_apk.sh           # custom output file name
#   AURA_SIGNING=release ... ./build_apk.sh         # see docs/development.md
#
# Environment:
#   ANDROID_HOME  Android SDK root (default: ../toolchain/sdk next to this repo)
#   JAVA_HOME     JDK 11+ (default: java/javac/keytool found on PATH)
#   AURA_DIAGNOSTICS  Set to 1 only for local testing of intent extras and app logging.
#
# Toolchain layout expected under $ANDROID_HOME:
#   build-tools/<version>/{aapt2,zipalign,lib/d8.jar,lib/apksigner.jar}
#   platforms/<version>/android.jar
set -euo pipefail
set +x
# Keep passphrases out of tool arguments and unrelated child environments.
export -n AURA_STORE_PASS AURA_KEY_PASS
export MSYS_NO_PATHCONV=1

fail_build() {
  echo "!! $*" >&2
  exit 1
}

HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$HERE"
ROOT_DIR="$(cd "$HERE/.." && pwd)"
EXE=""
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*)
    PROJ="$(cygpath -m "$HERE")"
    ROOT_DIR="$(cygpath -m "$ROOT_DIR")"
    EXE=".exe"
    ;;
esac

SDK="${ANDROID_HOME:-$ROOT_DIR/toolchain/sdk}"
if [[ "$EXE" == .exe ]]; then
  SDK="$(cygpath -am "$SDK")"
  if [[ -n "${JAVA_HOME:-}" ]]; then JAVA_HOME="$(cygpath -am "$JAVA_HOME")"; fi
fi

APP_ID="${APP_ID:-io.github.aura.tvlauncher}"
case "${AURA_DIAGNOSTICS:-0}" in
  0) DIAGNOSTICS=false ;;
  1) DIAGNOSTICS=true
     echo "!! Local diagnostics enabled: external intents and app logs. Do not distribute." >&2 ;;
  *) echo "!! AURA_DIAGNOSTICS must be 0 or 1" >&2; exit 1 ;;
esac
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0}"
SIGNING="${AURA_SIGNING-debug}"
GENERATE_DEBUG=false
case "$SIGNING" in
  debug)
    if [[ -n "${AURA_CERT_SHA256+x}${AURA_KEY_ALIAS+x}${AURA_STORE_PASS+x}${AURA_KEY_PASS+x}" ]]; then
      fail_build "Release settings require explicit AURA_SIGNING=release"
    fi
    if [[ -z "${KEYSTORE+x}" ]]; then
      KEYSTORE="$PROJ/keys/aura-debug.keystore"
      GENERATE_DEBUG=true
    fi
    AURA_KEY_ALIAS=androiddebugkey
    AURA_STORE_PASS=android
    AURA_KEY_PASS=android
    OUT_NAME="${OUT_NAME:-AuraTV-1.0}"
    ;;
  release)
    [[ "$DIAGNOSTICS" == false ]] || fail_build "Cannot sign a diagnostic APK for release"
    [[ -n "${KEYSTORE:-}" && -n "${AURA_KEY_ALIAS:-}" && -n "${AURA_STORE_PASS:-}" ]] ||
      fail_build "Release requires KEYSTORE, AURA_KEY_ALIAS and AURA_STORE_PASS"
    [[ "${AURA_KEY_ALIAS,,}" != androiddebugkey ]] || fail_build "Debug alias rejected"
    [[ "${AURA_CERT_SHA256:-}" =~ ^[[:xdigit:]]{64}$ ]] || fail_build "Expected AURA_CERT_SHA256 (64 hex digits)"
    AURA_CERT_SHA256="${AURA_CERT_SHA256,,}"
    AURA_KEY_PASS="${AURA_KEY_PASS:-$AURA_STORE_PASS}"
    OUT_NAME="${OUT_NAME:-AuraTV-$VERSION_NAME-release}"
    ;;
  *) fail_build "AURA_SIGNING must be debug or release" ;;
esac
if [[ "$GENERATE_DEBUG" == false && ( ! -f "$KEYSTORE" || ! -r "$KEYSTORE" ) ]]; then
  fail_build "Explicit KEYSTORE must be an existing readable file"
fi
[[ "$OUT_NAME" != */* && "$OUT_NAME" != *\\* ]] || fail_build "OUT_NAME must be a filename"
if [ "$DIAGNOSTICS" = true ]; then OUT_NAME="$OUT_NAME-diagnostic"; fi

if [[ ! "$VERSION_CODE" =~ ^[1-9][0-9]{0,9}$ ]] || (( VERSION_CODE > 2147483647 )); then
  echo "!! VERSION_CODE must be a positive 32-bit decimal integer" >&2
  exit 1
fi

if [ ! -d "$SDK/build-tools" ]; then
  echo "!! No Android SDK build-tools at $SDK/build-tools" >&2
  echo "   Set ANDROID_HOME, or place build-tools + a platform there." >&2
  exit 1
fi

BT_NAME="${AURA_BUILD_TOOLS:-$(ls "$SDK/build-tools" | sort -V | tail -1)}"
PLATFORM_NAME="${AURA_PLATFORM:-$(ls "$SDK/platforms" | sort -V | tail -1)}"
SDK="$(cd "$SDK" && pwd)"
if [[ "$EXE" == .exe ]]; then SDK="$(cygpath -am "$SDK")"; fi
BT="$SDK/build-tools/$BT_NAME"
ANDROID_JAR="$SDK/platforms/$PLATFORM_NAME/android.jar"

AAPT2="$BT/aapt2$EXE"
ZIPALIGN="$BT/zipalign$EXE"
D8_JAR="$BT/lib/d8.jar"
APKSIGNER_JAR="$BT/lib/apksigner.jar"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA="$JAVA_HOME/bin/java"
  JAVAC="$JAVA_HOME/bin/javac"
  KEYTOOL="$JAVA_HOME/bin/keytool"
else
  JAVA="$(command -v java)"
  JAVAC="$(command -v javac)"
  KEYTOOL="$(command -v keytool)"
fi

if [[ "$EXE" == .exe ]]; then KEYSTORE="$(cygpath -am "$KEYSTORE")"; fi

if [[ "$SIGNING" == release ]]; then
  # Compare with a separately trusted fingerprint before signing anything.
  PIN="$(AURA_STORE_PASS="$AURA_STORE_PASS" "$KEYTOOL" -exportcert \
    -keystore "$KEYSTORE" -alias "$AURA_KEY_ALIAS" -storepass:env AURA_STORE_PASS \
    | sha256sum | cut -d ' ' -f1)" || fail_build "Cannot read the signing certificate"
  [[ "$PIN" == "$AURA_CERT_SHA256" ]] || fail_build "Signing certificate mismatch"
fi
echo "== toolchain: $BT_NAME / $PLATFORM_NAME"
echo "== applicationId: $APP_ID"
echo "== signing mode: $SIGNING"
rm -rf "$PROJ/build/gen" "$PROJ/build/classes" "$PROJ/build/dex"
mkdir -p "$PROJ/build/gen" "$PROJ/build/classes" "$PROJ/build/dex" "$PROJ/dist"

# The manifest keeps a template package attribute; --rename-manifest-package
# stamps the build-time applicationId over it, and aapt2 derives R from that.
echo "== aapt2 compile/link"
"$AAPT2" compile --dir "$PROJ/res" -o "$PROJ/build/res.zip"
"$AAPT2" link -o "$PROJ/build/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$PROJ/AndroidManifest.xml" \
  -R "$PROJ/build/res.zip" \
  -A "$PROJ/assets" \
  --java "$PROJ/build/gen" \
  --rename-manifest-package "$APP_ID" \
  --min-sdk-version 26 --target-sdk-version 28 \
  --replace-version --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --auto-add-overlay

# Compile out diagnostic entry points in normal builds. Never set android:debuggable.
cat > "$PROJ/build/gen/BuildOptions.java" <<EOF
package io.github.aura.tvlauncher;
final class BuildOptions {
    static final boolean DIAGNOSTICS = $DIAGNOSTICS;
}
EOF

echo "== javac"
# Keep each filename as one argument, including spaces in checkout and SDK paths.
mapfile -d '' -t SOURCES < <(find "$PROJ/src" "$PROJ/build/gen" -name '*.java' -print0)
"$JAVAC" -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" \
  -d "$PROJ/build/classes" "${SOURCES[@]}"

echo "== d8"
# Relative class names also keep the Windows command line short.
(
cd "$PROJ/build/classes"
mapfile -d '' -t CLASSES < <(find . -name '*.class' -print0)
"$JAVA" -Xmx1024m -cp "$D8_JAR" com.android.tools.r8.D8 \
  --release --min-api 26 --lib "$ANDROID_JAR" \
  --output "$PROJ/build/dex" "${CLASSES[@]}"
)

echo "== add classes.dex"
python - "$PROJ/build/unsigned.apk" "$PROJ/build/dex/classes.dex" "$PROJ/build/unclasses.apk" <<'PY'
import shutil, sys, zipfile
src, dex, dst = sys.argv[1:4]
shutil.copyfile(src, dst)
with zipfile.ZipFile(dst, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex')
PY

echo "== zipalign"
"$ZIPALIGN" -f 4 "$PROJ/build/unclasses.apk" "$PROJ/build/aligned.apk"

if [[ "$GENERATE_DEBUG" == true && ! -e "$KEYSTORE" && ! -L "$KEYSTORE" ]]; then
  echo "== create local debug keystore"
  mkdir -p "$(dirname "$KEYSTORE")"
  "$KEYTOOL" -genkeypair -v -keystore "$KEYSTORE" \
    -storepass android -alias androiddebugkey -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

echo "== apksigner"
OUT="$PROJ/dist/$OUT_NAME.apk"
STAGE="$(mktemp -d "$PROJ/dist/.sign-XXXXXXXX")"
trap 'rm -rf "$STAGE"' EXIT
SIGNED="$STAGE/signed.apk"
AURA_STORE_PASS="$AURA_STORE_PASS" AURA_KEY_PASS="$AURA_KEY_PASS" \
"$JAVA" -jar "$APKSIGNER_JAR" sign \
  --ks "$KEYSTORE" --ks-key-alias "$AURA_KEY_ALIAS" \
  --ks-pass env:AURA_STORE_PASS --key-pass env:AURA_KEY_PASS \
  --v4-signing-enabled false --out "$SIGNED" "$PROJ/build/aligned.apk"
unset AURA_STORE_PASS AURA_KEY_PASS
VERIFY="$("$JAVA" -jar "$APKSIGNER_JAR" verify --min-sdk-version 26 --verbose --print-certs "$SIGNED")"
VERIFY="${VERIFY//$'\r'/}"
CERT="$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$VERIFY")"
[[ "$CERT" =~ ^[[:xdigit:]]{64}$ ]] || fail_build "Missing signer certificate"
if [[ "$SIGNING" == release ]]; then
  [[ "$CERT" == "$AURA_CERT_SHA256" ]] || fail_build "Final signer mismatch"
  grep -qx 'Number of signers: 1' <<<"$VERIFY" || fail_build "Expected one signer"
  if grep -qi '^Signer #1 certificate DN: .*CN=Android Debug' <<<"$VERIFY"; then
    fail_build "Debug certificate rejected"
  fi
fi
grep -E '^Verified using v[23] scheme|^Signer #1 certificate SHA-256 digest:' <<<"$VERIFY"
"$ZIPALIGN" -c 4 "$SIGNED"

echo "== badging"
BADGING="$("$AAPT2" dump badging "$SIGNED")"
printf '%s\n' "$BADGING" | sed -n '1,6p'
EXPECTED="package: name='$APP_ID' versionCode='$VERSION_CODE' versionName='$VERSION_NAME'"
if [[ "$BADGING" != "$EXPECTED"* ]]; then
  echo "!! APK package/version mismatch. Expected $EXPECTED" >&2
  exit 1
fi
mv -f "$SIGNED" "$OUT"
ls -lh "$OUT"
sha256sum "$OUT"
