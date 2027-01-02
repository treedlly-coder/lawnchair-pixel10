"""Exercise the real dock and provider selection code using an in-memory widget service."""
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SOURCE = ROOT / "src/com/android/launcher3/qsb"

# Only framework/launcher boundaries are faked. The SDK build checks the real API signatures.
FIXTURES = {
    "UserHandle": "package android.os; public record UserHandle(int id) {}",
    "ComponentName": """package android.content;
public record ComponentName(String getPackageName, String getClassName) {}""",
    "Process": """package android.os; public class Process {
    public static UserHandle myUserHandle() { return new UserHandle(0); }
}""",
    "Bundle": """package android.os; public class Bundle extends java.util.HashMap<String,Object> {
    public int getInt(String key, int initial) { return (int) getOrDefault(key, initial); }
    public void putInt(String key, int value) { put(key, value); }
    public void putParcelable(String key, Object value) { put(key, value); }
    public <T> T getParcelable(String key, Class<T> type) { return type.cast(get(key)); }
}""",
    "Intent": """package android.content; public class Intent {
    public android.os.Bundle extras = new android.os.Bundle();
    public Intent(String action) { assert "bind".equals(action) || "result".equals(action); }
    public Intent putExtra(String key, Object value) { extras.put(key, value); return this; }
    public int getIntExtra(String key, int initial) { return extras.getInt(key, initial); }
}""",
    "Context": "package android.content; public class Context {}",
    "Activity": """package android.app; public class Activity extends android.content.Context {
    public int request = -1;
    public android.content.Intent incoming;
    public static final int RESULT_OK = -1, RESULT_CANCELED = 0;
    public void startActivityForResult(android.content.Intent i, int code) { incoming = i; request = code; }
    public void startIntentSenderForResult(int code) { request = code; }
}""",
    "Launcher": "package com.android.launcher3; public class Launcher extends android.app.Activity {}",
    "LauncherPrefs": """package com.android.launcher3;
public class LauncherPrefs extends java.util.HashMap<String,Integer> {
    static LauncherPrefs prefs = new LauncherPrefs();
    public static LauncherPrefs getPrefs(Launcher l) { return prefs; }
    public int getInt(String key, int initial) { return getOrDefault(key, initial); }
    public LauncherPrefs edit() { return this; }
    public LauncherPrefs putInt(String key, int value) { put(key, value); return this; }
    public void apply() {}
}""",
    "R": """package com.android.launcher3; public class R { public static class string {
    public static int google_dock_connect = 1, google_dock_unavailable = 2;
}}""",
    "Executors": """package com.android.launcher3.util; public class Executors {
    public static java.util.concurrent.Executor MAIN_EXECUTOR = Runnable::run, UI_HELPER_EXECUTOR = Runnable::run;
}""",
    "Log": """package android.util; public class Log {
    public static void w(String t, String m, Throwable e) { assert e instanceof SecurityException : e; }
}""",
    "SizeF": "package android.util; public record SizeF(float w, float h) {}",
    "Gravity": "package android.view; public class Gravity { public static final int CENTER = 17; }",
    "RemoteViews": "package android.widget; public class RemoteViews {}",
    "Resources": """package android.content.res; public class Resources {
        public static class NotFoundException extends RuntimeException {}
        public String getResourcePackageName(int id) {
            if (id == 999) throw new NotFoundException();
            return id == 1 ? "host" : "com.google.android.googlequicksearchbox";
        }
        public String getResourceEntryName(int id) { return "search_widget_mic_button"; }
        public Resources getDisplayMetrics() { return this; }
        public final float density = 3;
    }""",
    "Rect": """package android.graphics; public class Rect {
        public int left, right;
        public void set(int l,int t,int r,int b) { left=l; right=r; }
        public int width() { return right-left; }
    }""",
    "Utilities": """package com.android.launcher3; public class Utilities {
        public static int getIconVisibleSizePx(int iconSize) {return Math.round(iconSize * .92f);}
    }""",
    "DeviceProfile": """package com.android.launcher3; import android.graphics.Rect;
    public class DeviceProfile {
        public int iconSizePx, numColumns, x;
        public final DeviceProfile inv = this, cellLayoutBorderSpacePx = this;
        public final Rect workspacePadding = new Rect(), cellLayoutPaddingPx = new Rect();
        public final Rect insets = new Rect();
        public Rect getInsets() { return insets; }
        public static int calculateCellWidth(int w,int gap,int n) {return (w-(n-1)*gap)/n;}
    }""",
    "View": """package android.view; public class View {
    public static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8, NO_ID = -1;
    public static final int LAYOUT_DIRECTION_RTL = 1, IMPORTANT_FOR_ACCESSIBILITY_NO = 2;
    boolean attached;
    java.util.function.Consumer<View> click;
    public View(android.content.Context c) {}
    public void setOnClickListener(java.util.function.Consumer<View> l) { click = l; clickable = true; }
    public void setClickable(boolean b) { clickable = b; }
    public void setFocusable(boolean b) {}
    public int accessibility;
    public void setImportantForAccessibility(int value) { accessibility = value; }
    public boolean hasOnClickListeners() { return click != null; }
    public boolean performClick() { if (!clickable) return false; tap(); return true; }
    public boolean isEnabled() { return enabled; }
    public boolean isShown() { return visibility == VISIBLE; }
    public boolean clickable, enabled = true;
    public void tap() { click.accept(this); }
    public boolean isAttachedToWindow() { return attached; }
    protected void onAttachedToWindow() { attached = true; }
    protected void onDetachedFromWindow() { attached = false; }
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {}
    public int left, width=1000, height=192, id=NO_ID, direction;
    public String label;
    public int getLayoutDirection() { return direction; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getLeft() { return left; }
    public int getId() { return id; }
    public CharSequence getContentDescription() { return label; }
    public int visibility = VISIBLE;
    public int getVisibility() { return visibility; }
    public void setVisibility(int value) { visibility = value; }
    public void requestLayout() {}
    protected void onLayout(boolean changed,int l,int t,int r,int b) {}
    protected void onVisibilityChanged(View v, int visibility) {}
    public void setPadding(int l, int t, int r, int b) {}
    public void removeCallbacks(Runnable r) {}
    public void post(Runnable r) { r.run(); }
    public android.content.res.Resources getResources() { return new android.content.res.Resources(); }
}""",
    "ViewGroup": """package android.view; public class ViewGroup extends View {
    public java.util.ArrayList<View> children = new java.util.ArrayList<>();
    public ViewGroup(android.content.Context c) { super(c); }
    public View getChildAt(int i) { return children.get(i); }
    public int getChildCount() { return children.size(); }
}""",
    "Button": """package android.widget; public class Button extends android.view.View {
    public int label;
    public Button(android.content.Context c) { super(c); }
    public void setText(int id) { label = id; }
}""",
    "FrameLayout": """package android.widget; import android.view.View;
public class FrameLayout extends android.view.ViewGroup {
    public static class LayoutParams {
        public static int WRAP_CONTENT = -2, MATCH_PARENT = -1;
        public LayoutParams(int a, int b, int c) {}
    }
    public FrameLayout(android.content.Context c) { super(c); }
    public View child;
    public void removeAllViews() { child = null; children.clear(); }
    public void addView(View v, LayoutParams lp) { addView(v, -1, -1); }
    public void addView(View v, int a, int b) { assert child == null; child = v; children.add(v); }
}""",
    "AppWidgetProviderInfo": """package android.appwidget;
import android.content.ComponentName;
import android.os.UserHandle;
public class AppWidgetProviderInfo {
    public static final int WIDGET_CATEGORY_HOME_SCREEN = 1, WIDGET_CATEGORY_SEARCHBOX = 4;
    public static final int WIDGET_FEATURE_RECONFIGURABLE = 1, WIDGET_FEATURE_CONFIGURATION_OPTIONAL = 4;
    public ComponentName provider, configure;
    public UserHandle user;
    public UserHandle getProfile() { return user; }
    public int widgetCategory, widgetFeatures;
}""",
    "AppWidgetHostView": """package android.appwidget;
public class AppWidgetHostView extends android.widget.FrameLayout {
    public AppWidgetProviderInfo info;
    public int id;
    public android.util.SizeF size;
    public AppWidgetHostView(android.content.Context c) { super(c); }
    public void updateAppWidget(android.widget.RemoteViews views) {}
    protected android.view.View getErrorView() { return null; }
    public AppWidgetProviderInfo getAppWidgetInfo() { return info; }
    public int getAppWidgetId() { return id; }
    public void updateAppWidgetSize(android.os.Bundle b, java.util.List<android.util.SizeF> list) {
        size = list.get(0);
    }
}""",
    "AppWidgetManager": """package android.appwidget;
import java.util.*;
import android.content.*;
import android.os.*;
public class AppWidgetManager {
    public static final String ACTION_APPWIDGET_BIND = "bind", EXTRA_APPWIDGET_ID = "id",
        EXTRA_APPWIDGET_OPTIONS = "opts", EXTRA_APPWIDGET_PROVIDER = "provider",
        EXTRA_APPWIDGET_PROVIDER_PROFILE = "profile", OPTION_APPWIDGET_HOST_CATEGORY = "category";
    public static final int INVALID_APPWIDGET_ID = 0;
    public static AppWidgetManager self = new AppWidgetManager();
    public boolean allowed, fail;
    public AppWidgetProviderInfo current;
    public static AppWidgetManager getInstance(Context c) { return self; }
    public Map<Integer,AppWidgetProviderInfo> hosts = new HashMap<>();
    public AppWidgetProviderInfo getAppWidgetInfo(int id) { return hosts.get(id); }
    public List<AppWidgetProviderInfo> getInstalledProvidersForPackage(String name, UserHandle handle) {
        return current == null ? List.of() : List.of(current);
    }
    public boolean bindAppWidgetIdIfAllowed(int id, UserHandle uid, ComponentName p, Bundle opt) {
        if (fail) throw new SecurityException("denied");
        if (allowed) hosts.put(id, current);
        return allowed;
    }
}""",
    "AppWidgetHost": """package android.appwidget;
import static android.appwidget.AppWidgetManager.self;
import android.content.Context;
public class AppWidgetHost {
    public static AppWidgetHost latest;
    public static int lastId;
    public boolean active;
    public AppWidgetHost(Context c, int id) { latest = this; }
    public int[] getAppWidgetIds() { return self.hosts.keySet().stream().mapToInt(v -> v).toArray(); }
    public int allocateAppWidgetId() { self.hosts.put(++lastId, null); return lastId; }
    public void deleteAppWidgetId(int id) { assert self.hosts.containsKey(id); self.hosts.remove(id); }
    public void startListening() { active = true; }
    public void stopListening() { active = false; }
    public void startAppWidgetConfigureActivityForResult(android.app.Activity l, int id, int flags,
                                                         int request, android.os.Bundle opts) {
        assert self.hosts.get(id).configure != null;
        l.startIntentSenderForResult(request);
    }
    public AppWidgetHostView createView(Context c, int id, AppWidgetProviderInfo info) {
        AppWidgetHostView v = onCreateView(c, id, info);
        v.info = info;
        v.id = id;
        return v;
    }
    protected AppWidgetHostView onCreateView(Context c, int id, AppWidgetProviderInfo i) { return null; }
    protected void onProvidersChanged() {}
    public void onAppWidgetRemoved(int id) {}
    public void change() { onProvidersChanged(); }
}""",
}


def check_dock():
    with tempfile.TemporaryDirectory(prefix="pixel-dock-") as temp:
        dest = Path(temp)
        for name, text in FIXTURES.items():
            (dest / f"{name}.java").write_text(text)
        suites = ["DockPolicyTest", "DockHostTest", "DockLayoutTest"]
        subprocess.run(["javac", "-d", dest, *dest.glob("*.java"),
                        SOURCE / "GoogleSearchProvider.java", SOURCE / "GoogleSearchDock.java",
                        SOURCE / "GoogleSearchWidget.java", SOURCE / "WorkspaceSearchSpan.java",
                        *(HERE / f"{name}.java" for name in suites)], check=True)
        for name in suites:
            subprocess.run(["java", "-ea", "-cp", dest, "com.android.launcher3.qsb." + name], check=True)
    app = ROOT / "lawnchair/src/app/lawnchair"
    for stale in ("hotseat/HotseatMode.kt", "qsb/LawnQsbLayout.kt", "qsb/LawnQsbUi.kt",
                  "ui/preferences/components/search/DockSearchPreferences.kt"):
        assert not (app / stale).exists(), stale
    assert "LawnchairAppSearchAlgorithm" in (app / "allapps/AllAppsSearchInput.kt").read_text()
    launcher = (SOURCE.parent / "Launcher.java").read_text()
    for hook in ("dock.restorePending(savedState, mPendingActivityRequestCode)",
                 "dock.savePending(outState)", "dock.onResult(requestCode, resultCode, data)"):
        assert hook in launcher
    quickstep = (ROOT / "quickstep/src/com/android/launcher3/uioverrides/QuickstepLauncher.java").read_text()
    for method in ("startIntentSenderForResult", "startActivityForResult"):
        section = quickstep.split("public void " + method + "(", 1)[1].split("\n    }", 1)[0]
        assert "mPendingActivityRequestCode = requestCode;" in section


if __name__ == "__main__":
    check_dock()
