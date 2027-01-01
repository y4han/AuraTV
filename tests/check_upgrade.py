"""Offline APK identity check before an upgrade. Never installs or modifies files."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile

parser = argparse.ArgumentParser()
parser.add_argument("previous", type=Path)
parser.add_argument("candidate", type=Path)
parser.add_argument("--test", action="store_true", help="allow Android Debug signatures for local test packages")
args = parser.parse_args()
bt = Path(os.environ["ANDROID_HOME"])/"build-tools"/os.getenv("AURA_BUILD_TOOLS", "35.0.0")

def read_apk(path):
    output = subprocess.check_output([bt/("aapt2.exe" if os.name=="nt" else "aapt2"),
                                      "dump", "badging", path], text=True)
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",output)
    if not package:
        raise SystemExit("Missing package metadata")
    signing = subprocess.check_output(["java","-jar",bt/"lib/apksigner.jar","verify",
        "--min-sdk-version","26","--verbose","--print-certs",path], text=True)
    digest = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]{64})$", signing, re.M)
    if len(digest)!=1:
        raise SystemExit("Expected exactly one signer")
    if not args.test and ("CN=Android Debug" in signing or "application-debuggable" in output):
        raise SystemExit("Debug package is not a release")
    return package[1], int(package[2]), package[3], digest[0], signing

old = read_apk(args.previous)
new = read_apk(args.candidate)
if new[0]!=old[0] or new[3]!=old[3] or new[1]<=old[1]:
    raise SystemExit("Upgrade requires the same package and certificate and a higher version code")
for scheme in ("v2", "v3"):
    if f"Verified using {scheme} scheme (APK Signature Scheme {scheme}): true" not in new[4]:
        raise SystemExit("Missing signature scheme " + scheme)
with ZipFile(args.candidate) as apk:
    if any(marker in apk.read("classes.dex") for marker in (b"force_intro",b"set_city",b"preview src=")):
        raise SystemExit("Diagnostic build rejected")
print("PASS upgrade metadata", new[0], old[1], "->", new[1], new[2], "certificate", new[3])
print(args.candidate.stat().st_size, "bytes SHA-256",sha256(args.candidate.read_bytes()).hexdigest())
