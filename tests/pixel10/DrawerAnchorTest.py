"""Exercise the real FastScrollRecyclerView with a vertical grid and changing adapter size."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
SOURCE = HERE.parents[1] / "src/com/android/launcher3/FastScrollRecyclerView.java"
STUBS = {
    "android.content.Context": "class Context {}",
    "android.util.AttributeSet": "interface AttributeSet {}",
    "android.view.View": """class View {
        public Object params;
        public Object getLayoutParams() { return params; }
        public int getHeight() { return 100; }
    }""",
    "android.view.MotionEvent": """class MotionEvent {
        public float getX() { return 0; }
        public float getY() { return 0; }
    }""",
    "android.view.accessibility.AccessibilityNodeInfo": """class AccessibilityNodeInfo {
        public void setScrollable(boolean b) {}
    }""",
    "androidx.annotation.Nullable": "@interface Nullable {}",
    "androidx.constraintlayout.widget.ConstraintLayout": "class ConstraintLayout {}",
    "androidx.recyclerview.widget.RecyclerView": """class RecyclerView extends android.view.View {
        public static final int NO_POSITION = -1, SCROLL_STATE_IDLE = 0;
        public static class LayoutParams { public int topMargin = 4; }
        public static class LayoutManager {}
        public LayoutManager manager;
        public int target = -1;
        public RecyclerView(android.content.Context c, android.util.AttributeSet a, int s) {}
        public android.content.Context getContext() { return null; }
        public LayoutManager getLayoutManager() { return manager; }
        public int getPaddingTop() { return 24; }
        public int getPaddingBottom() { return 0; }
        public int getMeasuredHeight() { return 100; }
        public int computeVerticalScrollRange() { return 20000; }
        public int computeVerticalScrollOffset() { return 4208; }
        public void onScrollStateChanged(int state) {}
        public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {}
        public boolean isLayoutSuppressed() { return false; }
        public void scrollToPosition(int position) { target = position; }
    }""",
    "androidx.recyclerview.widget.LinearLayoutManager": """class LinearLayoutManager extends RecyclerView.LayoutManager {
        public int visible = 45, top = -10, count = 200, restored, offset, requests;
        public android.view.View child = new android.view.View();
        public int findFirstVisibleItemPosition() { return visible; }
        public android.view.View findViewByPosition(int p) { return p == visible ? child : null; }
        public int getItemCount() { return count; }
        public int getDecoratedTop(android.view.View child) { return top; }
        public void scrollToPositionWithOffset(int p, int y) {
            requests++;
            restored = p;
            offset = y;
        }
    }""",
    "com.android.launcher3.Utilities": """class Utilities {
        public static void mapCoordInSelfToDescendant(android.view.View a, android.view.View b, float[] f) {}
    }""",
    "com.android.launcher3.testing.shared.TestProtocol": """class TestProtocol {
        public static final String SCROLL_FINISHED_MESSAGE = "";
    }""",
    "com.android.launcher3.compat.AccessibilityManagerCompat": """class AccessibilityManagerCompat {
        public static void sendTestProtocolEventToTest(Object c, String m) {}
    }""",
    "com.android.launcher3.views.RecyclerViewFastScroller": """class RecyclerViewFastScroller extends android.view.View {
        public enum FastScrollerLocation { DRAWER }
        public void setRecyclerView(Object rv) {}
        public void setFastScrollerLocation(FastScrollerLocation loc) {}
        public int getThumbHeight() { return 10; }
        public void setThumbOffsetY(int y) {}
        public boolean shouldBlockIntercept(int x, int y) { return false; }
        public void reattachThumbToScroll() {}
    }""",
    "motion.Drawer": """class Drawer extends com.android.launcher3.FastScrollRecyclerView {
        boolean remember = true;
        Drawer() { super(null); }
        protected boolean rememberPosition() { return remember; }
        public void onUpdateScrollbar(int dy) {}
        public CharSequence scrollToPositionAtProgress(float f) { return ""; }

        public static void main(String[] args) {
            Drawer drawer = new Drawer();
            var grid = new androidx.recyclerview.widget.LinearLayoutManager();
            drawer.manager = grid;
            grid.child.params = new LayoutParams();
            drawer.onScrollStateChanged(SCROLL_STATE_IDLE);
            drawer.restoreScrollPosition();
            assert grid.requests == 0 : "no relayout of retained grid";
            grid.visible = 0;
            drawer.restoreScrollPosition();
            assert grid.requests == 1 && grid.restored == 45 && grid.offset == -38 : "item and offset";
            grid.count = 0;
            drawer.restoreScrollPosition();
            assert grid.requests == 1 : "avoid empty adapter";
            grid.count = 20;
            drawer.restoreScrollPosition();
            assert grid.requests == 2 && grid.restored == 19 && grid.offset == 0 : "shrunken grid";
            drawer.remember = false;
            drawer.scrollToTop();
            drawer.remember = true;
            drawer.restoreScrollPosition();
            assert drawer.target == 0 && grid.requests == 2 : "reset cleared anchor";
            System.out.println("PASS: drawer mixed rows, padding, retained layout, empty/shorter adapter and reset");
        }
    }""",
}


if __name__ == "__main__":
    with TemporaryDirectory(prefix="pixel-drawer-") as temp:
        root = Path(temp)
        for symbol, code in STUBS.items():
            package, name = symbol.rsplit(".", 1)
            (root / f"{name}.java").write_text(f"package {package};\npublic {code}\n")
        subprocess.run(["javac", "-d", root, *root.glob("*.java"), SOURCE], check=True)
        subprocess.run(["java", "-ea", "-cp", root, "motion.Drawer"], check=True)
