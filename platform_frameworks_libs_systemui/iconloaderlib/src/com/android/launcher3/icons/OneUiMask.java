/*
 * Derived from Lawnchair's Sammy corner path. Licensed under Apache-2.0.
 */
package com.android.launcher3.icons;

import android.graphics.Path;
import android.graphics.Rect;

/** The single contour shared by launcher icons, icon storage, folders and transitions. */
public final class OneUiMask {
    private OneUiMask() {}

    // Control point insets relative to each half side. Keep the two axes distinct.
    private static final float X = .4431717f;
    private static final float Y = .14010102f;
    private static final float ROUND = .44777152f;

    public static Path path(Rect bounds) {
        Path result = new Path();
        add(result, bounds.left, bounds.top, bounds.right, bounds.bottom);
        return result;
    }

    /** Append without replacing earlier contours (for badges and composite paths). */
    public static void add(Path path, float left, float top, float right, float bottom) {
        addReveal(path, left, top, right, bottom, 0f, 0f);
    }

    /** Interpolate the four cubics to the rounded window of an opening folder or app. */
    public static void addReveal(Path path, float l, float t, float r, float b,
            float endRadius, float progress) {
        if (r <= l || b <= t) return;
        float halfW = (r - l) * .5f;
        float halfH = (b - t) * .5f;
        float p = Math.max(0f, Math.min(1f, progress));
        float radius = Math.max(0f, Math.min(endRadius, Math.min(halfW, halfH)));
        float rx = halfW * (1f - p) + radius * p;
        float ry = halfH * (1f - p) + radius * p;
        float dx = rx * (X + (ROUND - X) * p);
        float dy = ry * (Y + (ROUND - Y) * p);
        path.moveTo(r - rx, t);
        path.cubicTo(r - dx, t, r, t + dy, r, t + ry);
        if (ry < halfH) path.lineTo(r, b - ry);
        path.cubicTo(r, b - dy, r - dx, b, r - rx, b);
        if (rx < halfW) path.lineTo(l + rx, b);
        path.cubicTo(l + dx, b, l, b - dy, l, b - ry);
        if (ry < halfH) path.lineTo(l, t + ry);
        path.cubicTo(l, t + dy, l + dx, t, l + rx, t);
        path.close();
    }
}
