#!/usr/bin/env bash
# Run from a disposable copy of the checked-in build inputs. Never load local keys.
set -euo pipefail
set +x
umask 077
cd "$(dirname "$0")/.."
unset KEYSTORE AURA_KEY_ALIAS AURA_STORE_PASS AURA_KEY_PASS AURA_SIGNING AURA_CERT_SHA256
unset APP_ID OUT_NAME VERSION_CODE VERSION_NAME AURA_DIAGNOSTICS PYTHONOPTIMIZE
export ANDROID_HOME="${ANDROID_HOME:-$PWD/toolchain/sdk}"
[[ -d "$ANDROID_HOME/build-tools" && -d "$ANDROID_HOME/platforms" ]]
export ANDROID_HOME="$(cd "$ANDROID_HOME" && pwd)"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/app"
cp -R app/{src,res,assets,AndroidManifest.xml,build_apk.sh} "$work/app/"
cp -R tests "$work/"
cd "$work"

bash tests/offline/run.sh
bash tests/signing.sh
./app/build_apk.sh
APP_ID=com.example.auratv.check VERSION_CODE=2 VERSION_NAME=1.1 OUT_NAME=variant ./app/build_apk.sh
APP_ID=com.example.auratv.diag OUT_NAME=local AURA_DIAGNOSTICS=1 ./app/build_apk.sh

python3 tests/offline/privacy.py app/dist/AuraTV-1.0.apk app/dist/local-diagnostic.apk
python3 tests/verify_apks.py
APP_ID=com.example.auratv.check VERSION_CODE=3 VERSION_NAME=1.2 OUT_NAME=upgrade bash app/build_apk.sh
python3 tests/check_upgrade.py --test app/dist/variant.apk app/dist/upgrade.apk
for old in AuraTV-1.0 upgrade; do
  if python3 tests/check_upgrade.py --test "app/dist/$old.apk" app/dist/variant.apk; then
    echo "Invalid upgrade accepted" >&2
    exit 1
  fi
done
echo "PASS package changes and downgrades rejected"
bash tests/target35.sh
