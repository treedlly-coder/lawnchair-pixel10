package com.android.launcher3.folder;

/** Geometry shared by every page of a folder with its labels hidden. All units are pixels. */
public final class CompactFolderGrid {
    public final int cellSize;
    public final int iconSize;
    public final int padding;
    private final int indicatorSpace;

    public CompactFolderGrid(int requestedIconSize, int outerPadding, int cellPadding,
            int columns, int rows, int availableWidth, int availableHeight) {
        padding = outerPadding;
        indicatorSpace = outerPadding + cellPadding;
        // Fit a full page, including its dots. Keep the same pitches on a sparse last page.
        int maxWidth = (availableWidth - 2 * padding) / Math.max(1, columns);
        int maxHeight = (availableHeight - 2 * padding - indicatorSpace) / Math.max(1, rows);
        int preferred = requestedIconSize + 2 * cellPadding;
        cellSize = Math.max(1, Math.min(preferred, Math.min(maxWidth, maxHeight)));
        iconSize = Math.min(requestedIconSize, cellSize);
    }

    public int bottomPadding(boolean paged) {
        return paged ? 0 : padding;
    }

    public int footerHeight(boolean paged) {
        return paged ? indicatorSpace + padding : 0;
    }
}
