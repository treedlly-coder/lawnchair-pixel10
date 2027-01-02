"""Run the production Google provider policy against synthetic package/profile declarations."""
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SOURCE = ROOT / "src/com/android/launcher3/qsb"
FIXTURES = {
    "UserHandle.java": """package android.os;
public record UserHandle(int id) {}
""",
    "ComponentName.java": """package android.content;
public record ComponentName(String getPackageName, String getClassName) {}
""",
    "AppWidgetProviderInfo.java": """package android.appwidget;
import android.content.ComponentName;
import android.os.UserHandle;
public class AppWidgetProviderInfo {
    public static final int WIDGET_CATEGORY_HOME_SCREEN = 1, WIDGET_CATEGORY_SEARCHBOX = 4;
    public static final int WIDGET_FEATURE_RECONFIGURABLE = 1, WIDGET_FEATURE_CONFIGURATION_OPTIONAL = 4;
    public ComponentName provider, configure;
    public UserHandle user;
    public UserHandle getProfile() { return user; }
    public int widgetCategory, widgetFeatures;
}
""",
}


def check_dock():
    with tempfile.TemporaryDirectory(prefix="pixel-dock-") as temp:
        dest = Path(temp)
        for file, text in FIXTURES.items():
            (dest / file).write_text(text)
        subprocess.run(["javac", "-d", dest, *dest.glob("*.java"),
                        SOURCE / "GoogleSearchProvider.java", HERE / "DockPolicyTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", dest, "com.android.launcher3.qsb.DockPolicyTest"], check=True)
    app = ROOT / "lawnchair/src/app/lawnchair"
    for stale in ("hotseat/HotseatMode.kt", "qsb/LawnQsbLayout.kt", "qsb/LawnQsbUi.kt",
                  "ui/preferences/components/search/DockSearchPreferences.kt"):
        assert not (app / stale).exists(), stale
    dock = (SOURCE / "GoogleSearchDock.java").read_text()
    for token in ("ACTION_APPWIDGET_BIND", "EXTRA_APPWIDGET_PROVIDER_PROFILE",
                  "mHost.deleteAppWidgetId", "mHost.stopListening()", "mHost.createView",
                  "mManager.getAppWidgetInfo(mPendingId)", "mWidget.updateAppWidgetSize"):
        assert token in dock, token
    assert "deleteHost(" not in dock and "deleteAllHosts(" not in dock
    assert "LawnchairAppSearchAlgorithm" in (app / "allapps/AllAppsSearchInput.kt").read_text()


if __name__ == "__main__":
    check_dock()
