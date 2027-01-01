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
                 "wallpaper_depth_effect_description", "profile_restore_unavailable", "settings_button_text"):
        assert re.search(r"[\u4e00-\u9fff]", text[name]), name
    assert not any("persian" in name or "Lawnchair" in value for name, value in text.items())
    assert not (APP / "root/RootHelper.kt").exists()
    build = (ROOT / "build.gradle").read_text()
    for stale in ("libs.libsu.service", "coreLibraryDesugaring", "generateLocaleConfig = true",
                  "pseudoLocalesEnabled = true", 'Lawnchair P10'):
        assert stale not in build
    assert "libs.libsu.core" in build
    for key in ("accessibility_service_description", "generic_a11y_hint", "dt2s_admin_hint"):
        assert "performGlobalAction" not in text[key] and "`" not in text[key]
    assert text["generic_a11y_hint"].count("%1$s") == 1
    assert "无障碍" in text["generic_a11y_hint"] and "设备管理员" not in text["generic_a11y_hint"]
    assert "设备管理员" in text["dt2s_admin_hint"] and "无障碍" not in text["dt2s_admin_hint"]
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
    print("PASS distinct accessibility and device admin messages and API 37 shell path")
    print("PASS default Simplified Chinese, PixelChair edition and retired dependencies")


def check_apk(apk, tools, label):
    def dump(*args):
        return subprocess.check_output([tools / "aapt2", "dump", *args, apk], text=True)
    info = dump("badging")
    assert f"application-label:'{label}'" in info, label
    assert "versionCode='601' versionName='0.6.1'" in info
    locales = set(re.findall(r"'([^']+)'", next(s for s in info.splitlines() if s.startswith("locales:"))))
    assert locales and locales <= {"--_--", "zh", "zh-CN", "zh-Hans", "zh-Hans-CN"}, sorted(locales)
    manifest = dump("xmltree", "--file", "AndroidManifest.xml")
    assert "android:localeConfig" not in manifest
    assert "RootHelper" not in manifest
    with ZipFile(apk) as z:
        libs = {(s["groupId"], s["artifactId"]) for s in json.loads(z.read("assets/licenses.json"))}
        assert ("com.github.topjohnwu.libsu", "service") not in libs
        assert ("com.github.topjohnwu.libsu", "core") in libs
        assert not any(k == "desugar_jdk_libs" for _, k in libs)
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
