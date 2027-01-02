"""Inspect the actual R8 output. Optional argument selects a locally signed APK."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile

sys.dont_write_bytecode = True
from verify import ROOT, V3_APPS, V3_RESOURCES, check_icon_pixels

if not __debug__:
    sys.exit("Assertions must be enabled.")
sdk = os.getenv("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]
tools = Path(sdk) / "build-tools/37.0.0"
build = ROOT / "build"
if len(sys.argv) == 2:
    apk = Path(sys.argv[1])
    subprocess.run([tools / "apksigner", "verify", "--verbose", apk], check=True)
else:
    candidates = list((build / "outputs/apk").glob("**/release/*.apk"))
    assert len(candidates) == 1, candidates
    apk = candidates[0]
subprocess.run([tools / "zipalign", "-c", "-P", "16", "4", apk], check=True)


def dump(kind, *args):
    return subprocess.check_output([tools / "aapt2", "dump", kind, apk, *args], text=True)


info = dump("badging")
assert "name='app.lawnchair.pixel10' versionCode='901' versionName='0.9.1'" in info
assert "minSdkVersion:'37'" in info and "targetSdkVersion:'37'" in info
assert "application-debuggable" not in info
assert "launchable-activity: name='app.lawnchair.LawnchairLauncher'" in info
manifest = dump("xmltree", "--file", "AndroidManifest.xml")
assert "android.intent.category.HOME" in manifest
assert "android.intent.action.MAIN" in manifest
for permission in ("INTERNET", "READ_CONTACTS", "READ_MEDIA_AUDIO", "PACKAGE_USAGE_STATS",
                   "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "REQUEST_INSTALL_PACKAGES"):
    assert "android.permission." + permission + "'" not in info, permission
print("PASS PixelChair 0.9.1 (901), non-debuggable HOME, API 37, permission exclusions, 16 KiB alignment")

from edition import check_apk
check_apk(apk, tools, "PixelChair")
table = dump("resources")
icons = set(re.findall(r"resource 0x[0-9a-fA-F]+ drawable/(p10_v3_\w+)", table))
assert icons == V3_RESOURCES, icons ^ V3_RESOURCES
check_icon_pixels(apk, table)
art = ROOT / "lawnchair/res/drawable-nodpi"
with ZipFile(apk) as z:
    assert z.testzip() is None
    abi = {p.split("/")[1] for p in z.namelist() if p.startswith("lib/") and p.endswith(".so")}
    assert abi == {"arm64-v8a"}, abi
    dex = b"".join(z.read(p) for p in z.namelist() if re.fullmatch(r"classes\d*\.dex", p))
    assert b"|px3:" in dex and b"|px2:" not in dex
    for marker in (b"|relief3:", b"pref_iconRelief", b"google_dock_widget", b"com.autonavi.minimap",
                   b"com.brave.browser", b"com.dianping.v1", b"com.jingdong.app.mall",
                   b"com.nintendo.znca", b"com.microsoft.xboxone.smartglass", b"com.google.android.apps.messaging"):
        assert marker in dex, marker
    for obsolete in (b"|relief2:", b"pref_hotseatQsbCornerRadius", b"pref_searchHotseatTranparency", b"pref_searchStrokeWidth"):
        assert obsolete not in dex, obsolete
    for pkg, key in V3_APPS.items():
        assert pkg.encode() in dex, pkg
        rev = hashlib.sha256((art / f"p10_v3_{key}.png").read_bytes()).hexdigest()[:16]
        assert rev.encode() in dex, key
    assert not any("assets/flowerpot/" in p or p.endswith("google_fonts.json") for p in z.namelist())
    assert "assets/licenses.json" in z.namelist()
    libs = json.loads(z.read("assets/licenses.json"))
    versions = {(x["groupId"], x["artifactId"]): x["version"] for x in libs}
    required = {
        ("androidx.fragment", "fragment"): "1.9.2",
        ("androidx.fragment", "fragment-ktx"): "1.9.2",
        ("androidx.appcompat", "appcompat"): "1.8.0",
        ("androidx.appcompat", "appcompat-resources"): "1.8.0",
        ("androidx.coordinatorlayout", "coordinatorlayout"): "1.4.0",
        ("androidx.tracing", "tracing-android"): "2.0.5",
        ("com.squareup.okio", "okio-jvm"): "3.19.0",
        ("com.google.guava", "guava"): "33.8.0-android",
    }
    for key, version in required.items():
        assert versions.get(key) == version, (key, versions.get(key), version)
    assert ("com.google.accompanist", "accompanist-adaptive") not in versions
    print("PASS resolved Android runtime dependencies", *sorted(k[1] + "=" + v for k, v in required.items()))
    forbidden = ("com.squareup.retrofit2", "com.squareup.okhttp3", "com.squareup.leakcanary",
                 "io.coil-kt", "io.github.mrsluffy")
    assert not any(lib["groupId"].startswith(forbidden) or
                   "ui-text-google-fonts" in lib["artifactId"] for lib in libs)
    assert not any(lib["groupId"] == "dev.rikka.shizuku" for lib in libs)
    assert not any(lib["groupId"] == "com.google.dagger" and lib["artifactId"].startswith("hilt")
                   for lib in libs)
    assert not any(lib["groupId"] == "com.patrykmichalik.opto" and lib["artifactId"] == "compose"
                   for lib in libs)
print(f"PASS Release arm64-v8a, {len(icons)} V3 resources, {len(V3_APPS)} package matches and cache revisions")
print(f"PASS Release {len(libs)} packaged dependency records, Shizuku, libsu and Smartspacer absent")
print(apk.name, apk.stat().st_size, hashlib.sha256(apk.read_bytes()).hexdigest())
