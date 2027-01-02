package com.android.launcher3.qsb;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;

import com.android.launcher3.DeviceProfile;

class DockLayoutTest {
    private static int searches;

    private static View button(int x, int width, String label) {
        View view = new View(null);
        view.left = x;
        view.width = width;
        view.label = label;
        view.setOnClickListener(v -> { throw new AssertionError("wrong action"); });
        return view;
    }

    private static void controls() {
        var widget = new GoogleSearchWidget(null);
        var google = button(0, 130, "Google");
        var text = button(130, 450, "搜索");
        text.setOnClickListener(v -> searches++);
        var translate = button(580, 140, "翻译");
        var voice = new ViewGroup(null);
        voice.left = 720;
        voice.width = 140;
        voice.setOnClickListener(v -> { throw new AssertionError("voice"); });
        var mic = button(25, 90, "语音搜索");
        voice.children.add(mic);
        var lens = button(860, 140, "使用 Google 智能镜头搜索");
        var group = new ViewGroup(null);
        group.children.addAll(java.util.List.of(google, text, translate, voice, lens));
        widget.children.add(group);
        widget.onLayout(true, 0, 0, 1000, 192);
        assert google.isShown() && text.isShown() && translate.isShown();
        assert !voice.isShown() && !lens.isShown();
        assert widget.accessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO;
        widget.onLayout(false, 0, 0, 1000, 192);
        assert widget.performClick() && searches == 1;
        text.enabled = false;
        widget.performClick();
        assert searches == 1;
        text.enabled = true;

        // A reapply can replace a hidden target with an unrelated shortcut in the same view.
        widget.updateAppWidget(new RemoteViews());
        assert !widget.clickable;
        lens.label = "Weather";
        mic.label = null;
        mic.id = 2;
        widget.onLayout(false, 0, 0, 1000, 192);
        assert !voice.isShown() && lens.isShown();
        widget.updateAppWidget(new RemoteViews());
        mic.id = 1; // A launcher ID must not be mistaken for a Google ID.
        translate.id = 999; // Runtime-generated ID.
        widget.onLayout(false, 0, 0, 1000, 192);
        assert voice.isShown() && translate.isShown() && !widget.clickable;

        widget.direction = View.LAYOUT_DIRECTION_RTL;
        google.label = "Search by voice";
        lens.label = "Lens";
        widget.onLayout(true, 0, 0, 1000, 192);
        assert !google.isShown() && lens.isShown();
        widget.updateAppWidget(null);
        widget.children.clear();
        widget.children.add(button(0, 1000, "Search by voice or Lens"));
        widget.children.add(button(0, 140, "图片搜索"));
        widget.onLayout(true, 0, 0, 1000, 192);
        assert !widget.getChildAt(1).isShown();
        assert widget.getChildAt(0).isShown() && !widget.clickable;
    }

    private static void geometry() {
        var dp = new DeviceProfile();
        var span = new Rect();
        dp.insets.left = 18;
        dp.insets.right = 7;
        dp.workspacePadding.left = 26;
        dp.workspacePadding.right = 20;
        dp.cellLayoutPaddingPx.left = dp.cellLayoutPaddingPx.right = 6;
        for (int columns = 3; columns <= 8; columns++) {
            for (int width : new int[]{882, 1080, 1081, 1260, 1440}) {
                for (int gap : new int[]{0, 8, 13}) {
                    for (int icon : new int[]{88, 127, 156}) {
                        dp.numColumns = columns;
                        dp.iconSizePx = icon;
                        dp.cellLayoutBorderSpacePx.x = gap;
                        WorkspaceSearchSpan.measure(dp, width, span);
                        int usable = width - 50 - 33 - gap * (columns - 1);
                        int cell = usable / columns;
                        if (cell < icon) continue;
                        int first = 50 + (int) Math.ceil((usable % columns) / 2f) + cell / 2;
                        int last = first + (cell + gap) * (columns - 1);
                        int visible = Math.round(icon * .92f);
                        assert Math.abs(span.left - (first - visible / 2)) <= 1;
                        assert Math.abs(span.right - (last + visible / 2)) <= 1;
                        assert span.width() == last - first + visible;
                    }
                }
            }
        }
        dp.numColumns = 0;
        WorkspaceSearchSpan.measure(dp, 0, span);
        assert span.width() == 0;
    }

    public static void main(String[] args) {
        geometry();
        controls();
        System.out.println("PASS dock workspace alignment, Google mic/Lens filtering and search fallback");
    }
}
