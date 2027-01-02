package com.android.launcher3.qsb;

import android.graphics.Rect;

import com.android.launcher3.DeviceProfile;
import com.android.launcher3.Utilities;

/** Horizontal interval between the visible outside edges of the workspace's end icons. */
public final class WorkspaceSearchSpan {
    private WorkspaceSearchSpan() {}

    public static void measure(DeviceProfile dp, int width, Rect out) {
        Rect insets = dp.getInsets();
        int start = insets.left + dp.workspacePadding.left + dp.cellLayoutPaddingPx.left;
        int end = width - insets.right - dp.workspacePadding.right - dp.cellLayoutPaddingPx.right;
        int columns = dp.inv.numColumns;
        int gap = dp.cellLayoutBorderSpacePx.x;
        if (columns <= 0 || end <= start || width <= 0) {
            out.set(0, 0, Math.max(0, width), 0);
            return;
        }
        int cell = DeviceProfile.calculateCellWidth(end - start, gap, columns);
        int pitch = cell + gap;
        int unused = end - start - cell - (columns - 1) * pitch;
        // CellLayout puts the odd pixel on the left. BubbleTextView centers its drawable
        // within the cell, then the One UI mask uses only the normalized visible size.
        int visible = Utilities.getIconVisibleSizePx(dp.iconSizePx);
        int left = start + (unused + 1) / 2
                + (cell - dp.iconSizePx) / 2 + (dp.iconSizePx - visible) / 2;
        int right = left + (columns - 1) * pitch + visible;
        out.set(Math.max(0, left), 0, Math.min(width, right), 0);
    }
}
