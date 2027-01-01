#!/usr/bin/env bash
# Exercise signing in a disposable copy, never touching developer keys or outputs.
set -euo pipefail
set +x
umask 077
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$PWD/toolchain/sdk}"
test -d "$ANDROID_HOME/build-tools"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/app"
cp -R app/{src,res,assets,AndroidManifest.xml,build_apk.sh} "$work/app/"
cd "$work"
unset KEYSTORE AURA_KEY_ALIAS AURA_STORE_PASS AURA_KEY_PASS AURA_SIGNING AURA_CERT_SHA256 AURA_DIAGNOSTICS
export APP_ID=com.example.aura.signcheck VERSION_NAME=1.1 VERSION_CODE=2 OUT_NAME=probe

reject() {
  if env "$@" ./app/build_apk.sh > rejected.log 2>&1; then
    echo "Unexpected successful signing" >&2
    exit 1
  fi
  test ! -e app/dist/probe.apk
  test ! -e app/keys/aura-debug.keystore
  test ! -e missing.jks
}
reject AURA_SIGNING=invalid
reject KEYSTORE="$PWD/missing.jks"
reject AURA_SIGNING=release
reject AURA_KEY_ALIAS=example
reject VERSION_CODE=0
reject AURA_DIAGNOSTICS=2

export AURA_SIGNING=release AURA_KEY_ALIAS=example KEYSTORE="$PWD/check.jks"
export AURA_STORE_PASS="$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
export AURA_KEY_PASS="$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
keytool -genkeypair -alias "$AURA_KEY_ALIAS" -keystore "$KEYSTORE" -storetype JKS \
  -storepass:env AURA_STORE_PASS -keypass:env AURA_KEY_PASS \
  -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Local signing test" > keytool.log 2>&1
pin=$(keytool -exportcert -alias "$AURA_KEY_ALIAS" -keystore "$KEYSTORE" \
  -storepass:env AURA_STORE_PASS 2>> keytool.log | sha256sum | cut -d ' ' -f1)
export AURA_CERT_SHA256="$pin"
reject KEYSTORE="$PWD/missing.jks"
reject AURA_CERT_SHA256=invalid
reject AURA_CERT_SHA256="$(printf '%064d' 0)"
reject AURA_DIAGNOSTICS=1
reject AURA_KEY_ALIAS=androiddebugkey
reject AURA_KEY_PASS=wrong
test -z "$(find app/dist -name '.sign-*' -print)"
./app/build_apk.sh > signed.log
test -s app/dist/probe.apk
grep -Fqx "Signer #1 certificate SHA-256 digest: $pin" signed.log
grep -Fq 'Verified using v2 scheme (APK Signature Scheme v2): true' signed.log
grep -Fq 'Verified using v3 scheme (APK Signature Scheme v3): true' signed.log
test ! -e app/keys/aura-debug.keystore
python3 - <<'PY'
import os
from pathlib import Path
for key in ('AURA_KEY_PASS', 'AURA_STORE_PASS'):
    for name in ('rejected.log', 'signed.log', 'keytool.log'):
        if os.environ[key] in Path(name).read_text():
            raise SystemExit("Passphrase in test output")
PY
echo "PASS signing, certificate pinning, refusal cases and cleanup"
