#!/usr/bin/env bash
# Build a disposable compatibility probe. Do not change the release target.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$PWD/toolchain/sdk}"
export ANDROID_HOME="$(cd "$ANDROID_HOME" && pwd)"
unset KEYSTORE AURA_KEY_ALIAS AURA_STORE_PASS AURA_KEY_PASS AURA_SIGNING AURA_CERT_SHA256
unset AURA_DIAGNOSTICS PYTHONOPTIMIZE
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/app"
cp -R app/{src,res,assets,AndroidManifest.xml,build_apk.sh} "$tmp/app/"
cd "$tmp"
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
p=Path("app/AndroidManifest.xml")
ns = "{http://schemas.android.com/apk/res/android}"
root = ET.parse(p).getroot()
assert all(ns+"exported" in parent.attrib for parent in root.findall("./application/*")
           if parent.find("intent-filter") is not None)
assert root.find("queries") is None
queries = """<queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
        </intent>
    </queries>"""
p.write_text(p.read_text().replace('android:targetSdkVersion="28"', 'android:targetSdkVersion="35"')
             .replace("<application", queries + "\n    <application"))
p=Path("app/build_apk.sh")
p.write_text(p.read_text().replace("--target-sdk-version 28","--target-sdk-version 35"))
PY
export AURA_PLATFORM=android-35 AURA_BUILD_TOOLS=35.0.0
APP_ID=com.example.auratv.target35 VERSION_NAME=probe VERSION_CODE=1 OUT_NAME=target35 bash app/build_apk.sh
aapt="$ANDROID_HOME/build-tools/$AURA_BUILD_TOOLS/aapt2"
"$aapt" dump badging app/dist/target35.apk > badging
"$aapt" dump xmltree app/dist/target35.apk --file AndroidManifest.xml > manifest
grep -q "^targetSdkVersion:'35'" badging
grep -Eq "^(minSdkVersion|sdkVersion):'26'" badging
grep -q "leanback-launchable-activity:" badging
grep -q "E: queries" manifest
if grep -q QUERY_ALL_PACKAGES manifest; then exit 1; fi
wc -c < app/dist/target35.apk
echo "PASS disposable target 35 manifest, scoped queries, TV entry, exported flags and min 26"
