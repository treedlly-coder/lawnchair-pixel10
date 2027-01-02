"""Single-language, package continuity and runtime cleanup checks for PixelChair."""
import json
import os
from pathlib import Path
import re
import subprocess
from xml.etree import ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "lawnchair/src/app/lawnchair"
if not __debug__:
    raise SystemExit("Enable assertions.")


def check_sources():
    for directory in ("res", "quickstep/res", "lawnchair/res", "go/quickstep/res",
                      "wmshell/res", "modules/widgetpicker/res", "systemUI/shared/biometrics/res"):
        for folder in (ROOT / directory).glob("values-*"):
            if re.fullmatch(r"values-(?:[a-z]{2,3}(?:-r[A-Z]{2})?|b\+.*)", folder.name):
                assert not list(folder.glob("*.xml")), folder
    ls = ET.parse(ROOT / "lawnchair/res/values/strings.xml").getroot()
    text = {s.get("name"): "".join(s.itertext()) for s in ls if s.tag == "string"}
    for name in ("enable_cover_mode", "enable_cover_mode_description", "hide_private_space_in_search_results",
                 "wallpaper_depth_effect_description", "settings_button_text"):
        assert re.search(r"[\u4e00-\u9fff]", text[name]), name
    assert not any("persian" in name or "Lawnchair" in value for name, value in text.items())
    assert not (APP / "root/RootHelper.kt").exists()
    android = "{http://schemas.android.com/apk/res/android}"
    layers = ET.parse(ROOT / "res/drawable/ic_launcher_home.xml").getroot()
    assert layers.tag == "adaptive-icon"
    art = {layer.tag: layer.get(android + "drawable") for layer in layers}
    assert art == {"background": "@drawable/pixelchair_plate", "foreground": "@drawable/pixelchair_seat",
                   "monochrome": "@drawable/pixelchair_seat"}
    for resource in set(art.values()):
        vector = ET.parse(ROOT / ("res/" + resource[1:] + ".xml")).getroot()
        assert vector.tag == "vector" and vector.get(android + "viewportWidth") == "480"
    for directory, pattern in (("lawnchair", "ic_settings*"), (".", "ic_launcher_home*")):
        assert not list((ROOT / directory / "res").glob("mipmap*/" + pattern))
    assert not list((ROOT / "res").glob("drawable*/round_rect_folder.xml"))
    print("PASS A4 adaptive, themed and settings icon cleanup, legacy folder plates removed")
    build = (ROOT / "build.gradle").read_text()
    for stale in ("libs.libsu.service", "coreLibraryDesugaring", "generateLocaleConfig = true",
                  "pseudoLocalesEnabled = true", 'Lawnchair P10'):
        assert stale not in build
    for stale in ("libs.libsu", "libs.shizuku", "libs.smartspacer"):
        assert stale not in build
    for key in ("accessibility_service_description", "generic_a11y_hint", "dt2s_admin_hint",
                "glass_blur_enable", "font_picker_label", "gesture_double_tap", "restore_backup"):
        assert key not in text
    for name in ("Android.bp", "systemUI/shared/Android.bp", "prebuilts/libs/README.md", "build.gradle"):
        metadata = (ROOT / name).read_text().lower()
        assert "systemui-statsd" not in metadata and "framework-statsd" not in metadata, name
    assert not (ROOT / "prebuilts/libs/SystemUI-statsd-16.jar").exists()
    assert "restrictionbypass" not in (ROOT / "wmshell/build.gradle").read_text().lower()
    shell = (ROOT / "wmshell/shared/src/com/android/wm/shell/shared/TransitionUtil.java").read_text()
    assert "change.isAllowEnterPip()" in shell and "getAllowEnterPip(" not in shell
    app = ROOT / "lawnchair/src/app/lawnchair"
    lib = ROOT / "platform_frameworks_libs_systemui/iconloaderlib"
    for receiver in (app / "util/FlowUtils.kt", app / "icons/IconBroadcasts.kt", app / "theme/ThemeProvider.kt",
                     lib / "src/com/android/launcher3/icons/IconProvider.java",
                     lib / "src_full_lib/com/android/launcher3/icons/SimpleIconCache.java"):
        source = receiver.read_text()
        assert source.count(".registerReceiver(") == source.count("Context.RECEIVER_NOT_EXPORTED") == 1, receiver
    print("PASS explicit non-exported receivers for system icons, custom packs, time, battery, profiles and overlay")
    print("PASS removal of device admin controls and API 37 shell path")
    print("PASS default Simplified Chinese, PixelChair edition and retired dependencies")


def check_apk(apk, tools, label):
    def dump(*args):
        return subprocess.check_output([tools / "aapt2", "dump", *args, apk], text=True)
    info = dump("badging")
    assert f"application-label:'{label}'" in info, label
    assert "versionCode='901' versionName='0.9.1'" in info
    locales = set(re.findall(r"'([^']+)'", next(s for s in info.splitlines() if s.startswith("locales:"))))
    assert locales and locales <= {"--_--", "zh", "zh-CN", "zh-Hans", "zh-Hans-CN"}, sorted(locales)
    manifest = dump("xmltree", "--file", "AndroidManifest.xml")
    assert "android:localeConfig" not in manifest
    assert "RootHelper" not in manifest
    assert re.search(r"android:allowBackup[^\n]*=(?:false|0x0)\b", manifest)
    for forbidden in ("backupAgent", "READ_MEDIA_", "MANAGE_EXTERNAL_STORAGE", "BIND_ACCESSIBILITY_SERVICE",
                      "BIND_DEVICE_ADMIN", "ACCESS_SMARTSPACER", "permission.QSB", "SESSION_COMMITTED",
                      "APPWIDGET_HOST_RESTORED", "rikka.shizuku", "EXPAND_STATUS_BAR"):
        assert forbidden not in manifest, forbidden
    with ZipFile(apk) as z:
        fonts = [path for path in z.namelist()
                 if path.lower().endswith((".ttf", ".otf", ".ttc", ".woff", ".woff2"))
                 or "sarasa" in path.lower()]
        assert not fonts, fonts
        assert not re.search(r"resource 0x[0-9a-fA-F]+ font/", dump("resources"))
        print("PASS system fonts only, removed permissions and platform backup disabled")
        libs = {(s["groupId"], s["artifactId"]) for s in json.loads(z.read("assets/licenses.json"))}
        assert not any(group.startswith(("com.github.topjohnwu.libsu", "dev.rikka.shizuku",
                                         "com.kieronquinn.smartspacer")) for group, _ in libs)
        assert not any(k in {"desugar_jdk_libs", "accompanist-permissions"} for _, k in libs)
        for path in z.namelist():
            if not re.fullmatch(r"classes\d*\.dex", path):
                continue
            dex = z.read(path)
            for stale in (b"Lcom/android/quickstep/logging/StatsLogCompatManager",
                          b"Lcom/android/systemui/shared/system/SysUiStatsLog;"):
                assert stale not in dex, (path, stale)
    print("PASS no Quickstep statsd adapter or SysUiStatsLog in packaged DEX")
    print("PASS", label, "language configs", sorted(locales), "no RootHelper service or desugar library")


if __name__ == "__main__":
    check_sources()
    candidates = list((ROOT / "build/outputs/apk").glob("**/debug/*.apk"))
    assert len(candidates) == 1, candidates
    check_apk(candidates[0], Path(os.environ["ANDROID_HOME"]) / "build-tools/37.0.0", "PixelChair（调试版）")
