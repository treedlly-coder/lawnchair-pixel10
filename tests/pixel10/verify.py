"""Offline checks. Use the project's Gradle distribution and JDK 21 on PATH.
Optional --apk checks the output of :assembleLawnWithQuickstepPixelDebug.
"""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from xml.etree import ElementTree
from zipfile import ZipFile

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path.insert(0, str(HERE / "search"))
from run import kotlin_tools

APP = ROOT / "lawnchair/src/app/lawnchair"
ANDROID = "{http://schemas.android.com/apk/res/android}"
VARIANT = "LawnWithQuickstepPixelDebug"

V3_APPS = {
    "com.autonavi.minimap": "amap",
    "com.google.android.youtube": "youtube",
    "com.taobao.taobao": "taobao",
    "com.openai.chatgpt": "chatgpt",
    "com.tencent.mobileqq": "qq",
    "deepal.com.cn.app": "deepal",
    "com.google.earth": "earth",
    "com.chinarailway.globalticketing": "rail",
    "com.eg.android.AlipayGphone": "alipay",
    "com.kanlixiang.android": "ideal",
    "cn.samsclub.app": "sams",
    "com.MobileTicket": "rail",
    "com.chinamworld.bocmbci": "boc",
    "com.icbc": "icbc",
    "notion.id": "notion",
    "com.spotify.music": "spotify",
    "org.telegram.messenger": "telegram",
    "org.telegram.messenger.web": "telegram",
    "com.valvesoftware.android.steam.community": "steam",
    "com.tencent.weread": "weread",
    "com.xiaomi.smarthome": "mi",
}
V3_RESOURCES = {"p10_v3_" + name for name in V3_APPS.values()}

STUBS = {
    "Build.java": """package android.os;
public class Build {
    public static final String DEVICE = System.getProperty("device");
    public static class VERSION { public static final int SDK_INT = Integer.getInteger("api"); }
}""",
    "Display.java": """package android.view;
public class Display {
    public static final int DEFAULT_DISPLAY = 0;
    public int id;
    public int getDisplayId() { return id; }
}""",
    "PowerManager.java": """package android.os;
public class PowerManager {
    public int reads;
    public boolean saving;
    public boolean isPowerSaveMode() { reads++; return saving; }
}""",
    "PowerSaver.java": """package app.lawnchair.util;
public final class PowerSaver {
    public static boolean isOn(android.content.Context context) {
        return context.power.isPowerSaveMode();
    }
}""",
    "Context.java": """package android.content;
public class Context {
    public final android.os.PowerManager power = new android.os.PowerManager();
    public <T> T getSystemService(Class<T> type) { return type.cast(power); }
}""",
    "View.java": """package android.view;
public class View {
    public static final int VISIBLE = 0;
    public static final float REQUESTED_FRAME_RATE_CATEGORY_HIGH = -4f;
    public static final float REQUESTED_FRAME_RATE_CATEGORY_DEFAULT = Float.NaN;
    public final android.content.Context context = new android.content.Context();
    public Display display = new Display();
    public boolean attached = true, shown = true;
    public int visibility = VISIBLE, writes;
    public float vote = REQUESTED_FRAME_RATE_CATEGORY_DEFAULT;
    public boolean isAttachedToWindow() { return attached; }
    public int getWindowVisibility() { return visibility; }
    public boolean isShown() { return shown; }
    public Display getDisplay() { return display; }
    public android.content.Context getContext() { return context; }
    public float getRequestedFrameRate() { return vote; }
    public void setRequestedFrameRate(float v) { vote = v; writes++; }
}""",
    "Test.java": """import android.view.*;
import app.lawnchair.util.PixelScroll;
public class Test {
    public static void main(String[] args) {
        boolean supported = Boolean.parseBoolean(args[0]);
        View view = new View();
        PixelScroll list = new PixelScroll(view);
        list.setActive(false);
        view.display = null;
        list.setActive(true);
        view.display = new Display();
        view.display.id = 3;
        list.setActive(true);
        view.display.id = Display.DEFAULT_DISPLAY;
        view.attached = false;
        list.setActive(true);
        view.attached = true;
        view.shown = false;
        list.setActive(true);
        view.shown = true;
        view.visibility = 8;
        list.setActive(true);
        assert view.writes == 0 && view.context.power.reads == 0 : "hidden, detached or external";
        view.visibility = View.VISIBLE;
        list.setActive(true);
        list.setActive(true);
        if (!supported) {
            list.setActive(false);
            list.setDrawerProgress(.5f);
            list.setDrawerProgress(0f);
            assert view.writes == 0 && view.context.power.reads == 0 : "device gate";
            return;
        }
        assert view.vote == -4f && view.writes == 1 && view.context.power.reads == 1 : "scroll";
        View panel = new View();
        PixelScroll drawer = new PixelScroll(panel);
        drawer.setDrawerProgress(1f);
        drawer.setDrawerProgress(.75f);
        drawer.setDrawerProgress(.25f);
        assert panel.vote == -4f && panel.writes == 1 && panel.context.power.reads == 1;
        drawer.setDrawerProgress(0f);
        assert Float.isNaN(panel.vote) && panel.writes == 2 : "open";
        assert view.vote == -4f && view.writes == 1 : "do not interrupt fling";
        drawer.setDrawerProgress(.4f);
        view.visibility = 8;
        list.setActive(false);
        list.setActive(false);
        assert Float.isNaN(view.vote) && view.writes == 2 : "hidden window";
        assert panel.vote == -4f : "list idle does not cancel slide";
        drawer.setDrawerProgress(1f);
        assert Float.isNaN(panel.vote) && panel.writes == 4 : "closed";
        view.visibility = View.VISIBLE;
        list.setActive(true);
        view.display = null;
        list.setActive(false);
        assert Float.isNaN(view.vote) && view.writes == 4 : "release after detachment";
        panel.context.power.saving = true;
        drawer.setDrawerProgress(.5f);
        drawer.setDrawerProgress(.6f);
        drawer.setDrawerProgress(0f);
        assert panel.writes == 4 && panel.context.power.reads == 3 : "power saver";
        panel.context.power.saving = false;
        panel.vote = -4f;
        drawer.setDrawerProgress(.5f);
        drawer.setDrawerProgress(0f);
        assert panel.vote == -4f && panel.writes == 4 : "prior vote";
        panel.vote = Float.NaN;
        drawer.setDrawerProgress(.5f);
        assert panel.vote == -4f;
        panel.vote = 60f;
        drawer.setDrawerProgress(Float.NaN);
        assert panel.vote == 60f && panel.writes == 5 : "replacement vote";
        view.display = new Display();
        panel.vote = Float.NaN;
        drawer.setDrawerProgress(.7f);
        list.setActive(true);
        assert panel.vote == -4f && view.vote == -4f;
        PixelScroll.onPowerSaveChanged(true);
        assert Float.isNaN(panel.vote) && Float.isNaN(view.vote) : "release active votes";
        int reads = view.context.power.reads;
        for (int i = 0; i < 240; i++) list.setActive(true);
        assert view.context.power.reads == reads && Float.isNaN(view.vote);
        panel.vote = 60f;
        PixelScroll.onPowerSaveChanged(false);
        assert panel.vote == 60f && view.vote == -4f : "respect concurrent vote";
        PixelScroll.onPowerSaveChanged(true);
        list.setActive(false);
        panel.vote = Float.NaN;
        panel.attached = false;
        PixelScroll.onPowerSaveChanged(false);
        assert Float.isNaN(panel.vote) && Float.isNaN(view.vote) : "no idle/detached votes";
    }
}""",
}

def check_scroll(tmp):
    for name, body in STUBS.items():
        (tmp / name).write_text(body)
    subprocess.run(["javac", "-d", tmp, *tmp.glob("*.java"), APP / "util/PixelScroll.java"], check=True)
    for device, api, expected in [("frankel", 37, "true"), ("other", 37, "false"),
                                  ("frankel", 36, "false"), ("frankel", 38, "false")]:
        subprocess.run(["java", "-ea", "-cp", tmp, f"-Ddevice={device}", f"-Dapi={api}",
                        "Test", expected], check=True)
    print("PASS: frame rate votes, drawer/list overlap, visibility, live power saver and device/API gates (JVM)", flush=True)
    subprocess.run([sys.executable, HERE / "DrawerAnchorTest.py"], check=True)

def check_mask(tmp):
    fixture = tmp / "mask"
    fixture.mkdir()
    (fixture / "Rect.java").write_text("""package android.graphics;
public class Rect {
    public final int left, top, right, bottom;
    public Rect(int l,int t,int r,int b) { left=l; top=t; right=r; bottom=b; }
}""")
    (fixture / "Path.java").write_text("""package android.graphics;
import java.util.ArrayList;
public class Path {
    public final StringBuilder commands = new StringBuilder();
    public final ArrayList<Float> coords = new ArrayList<>();
    public void moveTo(float x,float y) { commands.append("M"); coords.add(x); coords.add(y); }
    public void lineTo(float x,float y) { commands.append("L"); coords.add(x); coords.add(y); }
    public void cubicTo(float a,float b,float c,float d,float e,float f) {
        commands.append("C");
        for (float value : new float[]{a,b,c,d,e,f}) coords.add(value);
    }
    public void close() { commands.append("Z"); }
}""")
    mask = ROOT / "platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/OneUiMask.java"
    subprocess.run(["javac", "-d", fixture, *fixture.glob("*.java"), mask,
                    HERE / "mask/MaskTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", fixture, "MaskTest"], check=True)


def check_icons(tmp):
    compiler, stdlib = kotlin_tools()
    jar = tmp / "icons.jar"
    art = ROOT / "lawnchair/res/drawable-nodpi"
    assert {p.stem for p in art.glob("p10_v3_*.png")} == V3_RESOURCES
    ids = {name: i for i, name in enumerate(sorted(V3_RESOURCES), 1)}
    resources = tmp / "R.kt"
    resources.write_text("package com.android.launcher3\nobject R { object drawable {\n" +
                         "".join(f"const val {name} = {i}\n" for name, i in ids.items()) + "} }\n")
    triples = []
    for pkg, name in V3_APPS.items():
        icon = "p10_v3_" + name
        triples.extend((pkg, str(ids[icon]), art / (icon + ".png")))
    subprocess.run([*compiler, "-no-stdlib", "-no-reflect", "-classpath", stdlib,
                    "-d", jar, resources, APP / "icons/PixelIconRules.kt", APP / "icons/PixelIconRenderer.kt",
                    APP / "data/folder/FolderSelection.kt", HERE / "FolderSelectionTest.kt",
                    *sorted((HERE / "render").glob("*.kt")), HERE / "PixelIconRulesTest.kt"], check=True)
    subprocess.run(["java", "-cp", os.pathsep.join(map(str, (jar, stdlib))),
                    "FolderSelectionTestKt"], check=True)
    for suite, args in (("PixelIconRulesTest", triples), ("RenderTest", [])):
        subprocess.run(["java", "-cp", os.pathsep.join(map(str, (jar, stdlib))),
                        f"app.lawnchair.icons.{suite}Kt", *args], check=True)


def check_icon_pixels(path, table):
    pairs = re.findall(r"resource 0x[0-9a-fA-F]+ drawable/(p10_v3_\w+)[^\n]*\n"
                       r"\s*\(nodpi[^)]*\) \(file\) (\S+)", table)
    assert len(pairs) == len(V3_RESOURCES) and {name for name, _ in pairs} == V3_RESOURCES, pairs
    args = []
    for name, entry in pairs:
        args.extend([ROOT / f"lawnchair/res/drawable-nodpi/{name}.png", entry])
    subprocess.run(["java", "-Djava.awt.headless=true", HERE / "PackagedIcons.java",
                    path, *args], check=True)


def check_resources(path):
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk:
        raise SystemExit("Set ANDROID_HOME for compiled resource checks")
    tools = Path(sdk) / "build-tools/37.0.0"
    suffix = ".exe" if os.name == "nt" else ""
    subprocess.run([tools / ("zipalign" + suffix), "-c", "-P", "16", "4", path], check=True)
    table = subprocess.check_output([tools / ("aapt2" + suffix), "dump", "resources", path])
    names = {s.decode() for s in re.findall(rb"resource 0x[0-9a-fA-F]+ [a-zA-Z0-9_]+/(\w+)", table)}
    icons = {s.decode() for s in re.findall(rb"resource 0x[0-9a-fA-F]+ drawable/(p10_v3_\w+)", table)}
    assert icons == V3_RESOURCES, icons ^ V3_RESOURCES
    check_icon_pixels(path, table.decode())
    assert b"layout/search_container_hotseat" not in table
    required = set("""
        enable_cover_mode launch_cover_app icon_pack
        icon_relief icon_relief_flat icon_relief_light icon_relief_floating
        google_dock_connect google_dock_unavailable
        home_screen_rotation_label hidden_apps_label app_drawer_folder_settings
    """.split())
    removed = set("""
        smartspace_mode_google smartspace_mode_smartspacer
        hotseat_qsb_bg_color qsb_default_view qsb_preview qsb_container_hotseat
        glass_live_wallpaper_capture_label glass_live_wallpaper_fps_label glass_live_wallpaper_fps_display
        glass_live_wallpaper_capture_no_shizuku glass_blur_radius glass_blur_max_opacity
        infinite_scrolling_label gesture_swipe_up gesture_swipe_down restore_backup
        sarasa_ui_sc font_weight_regular auto_add_shortcuts_label auto_add_shortcuts_description
        accessibility_service_config sleep_policy backup_restore backup_and_restore_label font_picker_label
        hotseat_auto_enrolled taskbar_edu_suggested_app_animation_description taskbar_edu_suggestions
        action_dismiss_prediction action_pin_prediction all_apps_predicted_icon_vertical_padding
        all_apps_prediction_row_separator all_apps_prediction_tip
        app_predictions_disable_reason_pre_q_description app_predictions_label caddy caddy_beta
        config_default_prediction_mode config_default_show_suggested_apps_at_drawer_top
        custom_folder_shape custom_icon_shape dismiss_prediction_label dismissed_prediction_apps_label
        dismissed_prediction_apps_label_with_count dock_pages dock_rows enforce_themed_icons_description
        enforce_themed_icons_title feed_default force_monochrome_description force_monochrome_label
        gesture_swipe_left gesture_swipe_right glass_blur_style_label glass_blur_style_liquid
        glass_blur_style_liquid_note glass_blur_style_standard glass_blur_unsupported
        glass_surface_sheets glass_texture_enable glass_texture_enable_description
        glass_texture_intensity global_predictions_label home_lawn_deck_description home_lawn_deck_label
        home_lawn_deck_label_beta hotsaet_tip_prediction_disabled hotsaet_tip_prediction_enabled
        hotseat_edu_accept hotseat_edu_dismiss hotseat_edu_message_migrate
        hotseat_edu_message_migrate_landscape hotseat_edu_title_migrate
        hotseat_edu_title_migrate_landscape hotseat_prediction_content_description
        hotseat_prediction_settings hotseat_tip_gaps_filled hotseat_tip_no_empty_slots
        icon_packs_intent_name invalid_nova_backup_file lawnchair_action_failed lawnchair_actions
        lawnicons_not_installed_description missing_usage_access_desc missing_usage_access_label
        nova_app_label nova_dock_label nova_folder_label nova_grid_label nova_grid_value
        nova_icon_pack_label nova_shortcut_label nova_widget_label pan_to_move_icon_description
        pan_to_move_icon_label pan_to_move_sensitivity_label pin_prediction please_wait
        prediction_mode_label prediction_mode_lawnchair prediction_mode_none prediction_mode_system
        prediction_system_settings prediction_weighted_usage_stats_description
        prediction_weighted_usage_stats_label pref_developer_options pref_key_swipe_down
        pref_key_swipe_left pref_key_swipe_right pref_key_swipe_up restore_nova_backup
        restore_nova_backup_description show_deck_layout show_deck_layout_description
        show_suggested_apps_at_drawer_top suggestion_pref_screen_title themed_badge_icon_background_color
        themed_badge_icon_color themed_icon_background_color themed_icon_color themed_icon_title
        themed_icons_description themed_icons_home_and_drawer_label themed_icons_home_label
        themed_icons_off_label themed_icons_source_title themed_icons_system title_app_suggestions
        transparent_background_icons_label what_to_apply_first
        workspace_increase_max_grid_size_description workspace_increase_max_grid_size_label
    """.split())
    assert not (required - names), required - names
    assert not (removed & names), removed & names
    assert not any(k.startswith("icon_shape_") for k in names)
    print(f"PASS: compiled resources, {len(required)} retained and {len(removed)} removed, 16 KiB alignment")


def check_package():
    artifacts = ROOT / "build"
    manifests = list((artifacts / "intermediates/packaged_manifests").glob(
        f"*/process{VARIANT}ManifestForPackage/AndroidManifest.xml"))
    assert len(manifests) == 1, manifests
    doc = ElementTree.parse(manifests[0]).getroot()
    assert doc.get("package") == "app.lawnchair.pixel10.debug"
    for prop in ("minSdkVersion", "targetSdkVersion"):
        assert doc.find("uses-sdk").get(ANDROID + prop) == "37"
    name = ANDROID + "name"
    app = doc.find("application")
    assert app.get(name) == "app.lawnchair.LawnchairApp"
    home = next(a for a in app.findall("activity") if a.get(name) == "app.lawnchair.LawnchairLauncher")
    assert home.get(ANDROID + "exported") == "true"
    assert any({"android.intent.action.MAIN", "android.intent.category.HOME",
                "android.intent.category.DEFAULT"} <= {e.get(name) for e in f}
               for f in home.findall("intent-filter"))
    perms = {e.get(name) for e in doc if e.tag.startswith("uses-permission")}
    removed = {"INTERNET", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "READ_CONTACTS",
               "READ_MEDIA_AUDIO", "REQUEST_INSTALL_PACKAGES", "PACKAGE_USAGE_STATS"}
    assert not perms.intersection("android.permission." + p for p in removed)
    assert not any(a.get(name) in {"app.lawnchair.START_ACTION", "android.intent.action.CREATE_SHORTCUT"}
                   for a in app.findall(".//intent-filter/action"))
    assert app.get(ANDROID + "allowBackup") == "false"
    assert app.get(ANDROID + "backupAgent") is None
    print("PASS: packaged manifest, SDK 37, HOME launcher and removed permissions")
    libs = json.loads((artifacts / f"reports/licensee/android{VARIANT}/artifacts.json").read_text())
    forbidden = ("com.squareup.retrofit2", "com.squareup.okhttp3", "io.coil-kt", "com.squareup.leakcanary", "com.squareup.haha")
    assert not any(lib["groupId"].startswith(forbidden) for lib in libs)
    assert not any("ui-text-google-fonts" in lib["artifactId"] or
                   lib["groupId"] == "io.github.mrsluffy" for lib in libs)
    assert not any(lib["groupId"] == "dev.rikka.shizuku" for lib in libs)
    print(f"PASS: {len(libs)} dependencies checked, Shizuku, Google Fonts, blur-engine and network clients absent")
    apks = []
    for meta in (artifacts / "outputs/apk").rglob("output-metadata.json"):
        output = json.loads(meta.read_text())
        if output["applicationId"] == doc.get("package") and output["variantName"] == "lawnWithQuickstepPixelDebug":
            apks.extend(meta.parent / item["outputFile"] for item in output["elements"])
    assert len(apks) == 1, apks
    check_resources(apks[0])
    forbidden_dex = (
        b"Lapp/lawnchair/smartspace/model/GoogleSmartspace;", b"Lapp/lawnchair/smartspace/model/Smartspacer;",
        b"Lapp/lawnchair/blur/", b"Lapp/lawnchair/theme/blur/", b"Lapp/lawnchair/font/",
        b"Lapp/lawnchair/gestures/", b"Lapp/lawnchair/backup/", b"Lapp/lawnchair/LawnchairAccessibilityService;",
        b"Lcom/android/launcher3/SessionCommitReceiver;", b"Lcom/android/launcher3/LauncherBackupAgent;",
        b"Lcom/android/launcher3/provider/RestoreDbTask;", b"Lcom/android/launcher3/AppWidgetsRestoredReceiver;",
        b"Lrikka/shizuku/", b"Lcom/topjohnwu/superuser/", b"Lcom/kieronquinn/app/smartspacer/",b"Lapp/lawnchair/icons/shape/", b"Lcom/android/launcher3/shapes/ShapesProvider;",
                     b"GeneralCustomIconShapeCreator", b"GeneralIconShape;", b"icon_shape_model",
                     b"custom_folder_shape", b"custom_icon_shape", b"prefs_wrapAdaptive",
                     b"/shape_options", b"enableLauncherIconShapes", b"Lapp/lawnchair/FeedBridge;", b"Lapp/lawnchair/search/algorithms/engine/",
                     b"Lapp/lawnchair/qsb/providers/", b"Lapp/lawnchair/bugreport/UploaderService;",
                     b"Lapp/lawnchair/search/LawnchairRecentSuggestionProvider;",
                     b"Lapp/lawnchair/ui/preferences/data/liveinfo/", b"Lretrofit2/", b"Lokhttp3/", b"Lcoil/")
    forbidden_dex += (
        b"|px2:", b"Lapp/lawnchair/icons/IconInsets;", b"Lapp/lawnchair/icons/PixelIconTable;",
        b"Ldev/blurengine/mrsluffy/", b"Lapp/lawnchair/theme/blur/ContentBackdrop;",
        b"Lapp/lawnchair/gestures/PanToMoveController;", b"Lapp/lawnchair/font/googlefonts/",
        b"Landroidx/compose/ui/text/googlefonts/", b"Lcom/android/launcher3/icons/mono/",
        b"Lapp/lawnchair/gestures/IconGestureListener;", b"Lapp/lawnchair/flowerpot/",
        b"Lapp/lawnchair/deck/", b"Lapp/lawnchair/predictions/", b"Lapp/lawnchair/blur/GlassNoise;",
        b"Lapp/lawnchair/backup/NovaBackupConverter;", b"RestoreNovaBackup", b"/lawnchairdebug",
        b"Lapp/lawnchair/gestures/ui/RunHandlerActivity;", b"Lapp/lawnchair/gestures/ui/LawnchairShortcutActivity;",
        b"Lcom/android/launcher3/appprediction/PredictionRowView;", b"Lcom/android/launcher3/uioverrides/PredictedAppIcon;",
        b"Lcom/android/launcher3/hybridhotseat/HotseatPredictionController;", b"pref_glassBlurStyle",
        b"pref_glassTextureEnabled", b"pref_panToMoveEnabled", b"pref_enableDebugMenu", b"AppGesturePreference",
        b"getGestureForAppCached", b"DebugMenuPreferences", b"FeatureFlagsPreference", b"DevOptionsUiHelper",
    )
    expected = {b"Lcom/android/launcher3/icons/OneUiMask;", b"oneui-v1:",
                b"Lapp/lawnchair/util/PixelScroll;", b"Lapp/lawnchair/icons/PixelIconRulesKt;",
                b"Lapp/lawnchair/search/algorithms/LawnchairAppSearchAlgorithm;"}
    expected.update({
        b"|px3:", b"Lapp/lawnchair/icons/PixelIconRendererKt;",
        b"Lapp/lawnchair/folder/FolderCoverModeGestureListener;",
        b"Lcom/android/launcher3/model/DockOverflowMigration;", b"Lapp/lawnchair/preferences2/DrawerLayoutMigration;",
    })
    expected.update(pkg.encode() for pkg in V3_APPS)
    with ZipFile(apks[0]) as apk:
        assert not any("assets/flowerpot/" in path or path.endswith("google_fonts.json") for path in apk.namelist())
        abi = {p.split("/")[1] for p in apk.namelist() if p.startswith("lib/") and p.endswith(".so")}
        assert abi == {"arm64-v8a"}, abi
        print("PASS: native libraries only for arm64-v8a")
        files = [p for p in apk.namelist() if re.fullmatch(r"classes\d*\.dex", p)]
        for path in files:
            dex = apk.read(path)
            for marker in forbidden_dex:
                assert marker not in dex, (path, marker)
            expected = {m for m in expected if m not in dex}
        assert not expected, expected
    print(f"PASS: {len(files)} DEX files checked for expected and removed classes and packages")

if __name__ == "__main__":
    if not __debug__:
        sys.exit("Run without -O to enable assertions.")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", action="store_true")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as d:
        check_mask(Path(d))
        check_scroll(Path(d))
        check_icons(Path(d))
    if args.apk:
        check_package()
