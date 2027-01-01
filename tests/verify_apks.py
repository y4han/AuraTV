"""Check packaged APK properties using only the Android SDK and Python 3."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile

dist = Path("app/dist")
sdk = Path(os.environ["ANDROID_HOME"])
bt_name = subprocess.check_output(["sort", "-V"], text=True,
    input="\n".join(p.name for p in (sdk/"build-tools").iterdir())).splitlines()[-1]
bt = sdk/"build-tools"/bt_name
variants = {
    "AuraTV-1.0.apk": ("io.github.aura.tvlauncher", "1", "1.0"),
    "variant.apk": ("com.example.auratv.check", "2", "1.1"),
    "local-diagnostic.apk": ("com.example.auratv.diag", "1", "1.0"),
}
certs = set()
normal_dex = set()
expected_permissions = {"android.permission." + name for name in
    ("INTERNET", "ACCESS_NETWORK_STATE", "RECEIVE_BOOT_COMPLETED")}

for name, (package, version, label) in variants.items():
    apk = dist/name
    info = subprocess.check_output([bt/"aapt2", "dump", "badging", apk], text=True)
    assert info.startswith(f"package: name='{package}' versionCode='{version}' versionName='{label}'")
    assert re.search(r"^(?:minSdkVersion|sdkVersion):'26'$", info, re.M)
    assert "targetSdkVersion:'28'" in info and "application-debuggable" not in info
    assert set(re.findall(r"^uses-permission[^:]*: name='([^']+)'", info, re.M)) == expected_permissions
    subprocess.run([bt/"zipalign", "-c", "4", apk], check=True)
    signing = subprocess.check_output(["java", "-jar", bt/"lib/apksigner.jar",
        "verify", "--min-sdk-version", "26", "--verbose", "--print-certs", apk], text=True)
    for scheme in ("v2", "v3"):
        assert f"Verified using {scheme} scheme (APK Signature Scheme {scheme}): true" in signing
    certs.add(re.search(r"Signer #1 certificate SHA-256 digest: ([0-9a-f]{64})", signing).group(1))
    with ZipFile(apk) as z:
        assert z.testzip() is None
        if not name.endswith("-diagnostic.apk"):
            normal_dex.add(hashlib.sha256(z.read("classes.dex")).digest())
        # aapt2 may add an API qualifier such as drawable-nodpi-v4.
        cards = list(Path("app/res/drawable-nodpi").glob("brand_*.jpg"))
        sounds = list(Path("app/res/raw").glob("sfx_hs_*.ogg"))
        assert (len(cards), len(sounds)) == (8, 3)
        for src in cards + sounds:
            matches = [p for p in z.namelist() if p.startswith("res/") and Path(p).name == src.name]
            assert len(matches) == 1 and z.read(matches[0]) == src.read_bytes(), src.name
    print(f"PASS {name} {apk.stat().st_size} bytes SHA-256 {hashlib.sha256(apk.read_bytes()).hexdigest()}")
assert len(certs) == len(normal_dex) == 1
print("PASS shared test certificate and identical normal DEX across application IDs")
