package com.android.launcher3.folder;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.FloatProperty;

import androidx.core.graphics.ColorUtils;

import com.android.launcher3.Utilities;

import app.lawnchair.util.LawnchairUtilsKt;
import app.lawnchair.wallpaper.WallpaperColorsCompat;
import app.lawnchair.wallpaper.WallpaperManagerCompat;

/** Expanded folder surface. Both reveal paths animate the same fraction, including on reversal. */
final class FolderPanelDrawable extends Drawable {
    private static final FloatProperty<FolderPanelDrawable> OPEN =
            new FloatProperty<>("folderPanelOpen") {
                @Override
                public Float get(FolderPanelDrawable panel) {
                    return panel.mProgress;
                }

                @Override
                public void setValue(FolderPanelDrawable panel, float progress) {
                    panel.setProgress(progress);
                }
            };

    private final Paint mPreview = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPanel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int[] mStops;
    private int mPreviewAlpha;
    private int mPanelAlpha;
    private float mProgress;
    private float mRadius;

    void refresh(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        mRadius = 28f * density;
        mPreview.setColor(LawnchairUtilsKt.resolveFolderPreviewColor(context));
        mPreviewAlpha = mPreview.getAlpha();
        int custom = LawnchairUtilsKt.getCustomFolderColor(context);
        int opacity = LawnchairUtilsKt.getFolderBackgroundAlpha(context);
        if (custom != 0) {
            // Manual colors are exact, including pure black.
            mStops = null;
            mPanel.setColor(custom);
            opacity = Math.round(opacity * (Color.alpha(custom) / 255f));
        } else {
            mPanel.setColor(Color.WHITE);
            mStops = Utilities.isDarkTheme(context)
                    ? new int[] {0xff516681, 0xff293c54, 0xff142236}
                    : porcelain(WallpaperManagerCompat.INSTANCE.get(context).getWallpaperColors());
        }
        // Draw only the panel's own shadow, never raise it above a dragged icon or popup.
        mPanel.setShadowLayer(10 * density, 0, 4 * density, 0x30102034);
        updateGradient(getBounds());
        setAlpha(opacity);
    }

    private static int[] porcelain(WallpaperColorsCompat wallpaper) {
        float[] hsl = new float[3];
        if (wallpaper != null) ColorUtils.colorToHSL(wallpaper.getPrimaryColor(), hsl);
        // Neutral or missing wallpapers use the mist-blue reference hue.
        if (hsl[1] < .12f) hsl[0] = 214f;
        hsl[1] = .68f;
        hsl[2] = .965f;
        int highlight = ColorUtils.HSLToColor(hsl);
        hsl[2] = .916f;
        int middle = ColorUtils.HSLToColor(hsl);
        hsl[2] = .878f;
        return new int[] {highlight, middle, ColorUtils.HSLToColor(hsl)};
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        updateGradient(bounds);
    }

    private void updateGradient(Rect bounds) {
        mPanel.setShader(mStops == null || bounds.isEmpty() ? null
                : new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                        mStops, null, Shader.TileMode.CLAMP));
    }

    float getCornerRadius() {
        return mRadius;
    }

    ObjectAnimator animator(boolean opening) {
        return ObjectAnimator.ofFloat(this, OPEN, mProgress, opening ? 1f : 0f);
    }

    float getProgress() {
        return mProgress;
    }

    void setProgress(float progress) {
        mProgress = Math.max(0f, Math.min(1f, progress));
        int top = Math.round(mProgress * mPanelAlpha);
        mPanel.setAlpha(top);
        // SRC_OVER attenuates the lower layer. Compensate so opaque endpoints stay opaque
        // and independent preview/panel opacity preferences interpolate without a dip.
        float target = mPreviewAlpha + mProgress * (mPanelAlpha - mPreviewAlpha);
        int bottom = top == 255 ? 0 : Math.round((target - top) * 255 / (255 - top));
        mPreview.setAlpha(Math.max(0, Math.min(255, bottom)));
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (mPreview.getAlpha() > 0) {
            canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, mRadius, mRadius, mPreview);
        }
        if (mPanel.getAlpha() > 0) {
            canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, mRadius, mRadius, mPanel);
        }
    }

    @Override
    public void getOutline(Outline outline) {
        outline.setRoundRect(getBounds(), mRadius);
    }

    @Override
    public int getAlpha() {
        return mPanelAlpha;
    }

    @Override
    public void setAlpha(int alpha) {
        mPanelAlpha = alpha;
        setProgress(mProgress);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        mPanel.setColorFilter(filter);
        mPreview.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
