package com.android.launcher3.qsb;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.Locale;

/** Keeps Google's own search surface, logo, theme and PendingIntent in the dedicated dock. */
class GoogleSearchWidget extends AppWidgetHostView {
    private final ArrayList<View> mHidden = new ArrayList<>(2);
    private View mSearch;

    GoogleSearchWidget(Context context) {
        super(context);
        // If the provider uses a separate search field, its former shortcut cells can be
        // outside that field. Taps left unhandled by Google's children use its search action.
        setOnClickListener(v -> {
            if (mSearch != null && mSearch.isShown() && mSearch.isEnabled()) mSearch.performClick();
        });
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    public void setPadding(int left, int top, int right, int bottom) {
        super.setPadding(0, 0, 0, 0);
    }

    @Override
    public void updateAppWidget(RemoteViews views) {
        // RemoteViews can reuse the same hierarchy and change what a particular cell does.
        for (View child : mHidden) {
            if (child.getVisibility() == INVISIBLE) child.setVisibility(VISIBLE);
        }
        mHidden.clear();
        mSearch = null;
        setClickable(false);
        super.updateAppWidget(views);
        requestLayout();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        mSearch = null;
        if (getWidth() > 0 && getHeight() > 0) {
            for (int i = 0; i < getChildCount(); i++) {
                inspect(getChildAt(i), 0, null);
            }
        }
        setClickable(mSearch != null && !mHidden.isEmpty());
    }

    // Do not depend on numeric IDs, child indices, or the phone's current resolution.
    // A control may consist of a tappable wrapper and a separately labelled image.
    private void inspect(View view, int offset, View button) {
        if (view.getVisibility() != VISIBLE) return;
        int left = offset + view.getLeft();
        int width = view.getWidth();
        int center = left + width / 2;
        int fromStart = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? getWidth() - center : center;
        boolean compact = width > 0 && width <= getWidth() / 3 && width <= getHeight() * 3 / 2;
        if (view.hasOnClickListeners() && view.isEnabled()) {
            if (compact && button == null) button = view;
            if (width > getWidth() / 3 && left <= getWidth() / 2
                    && left + width >= getWidth() / 2 && !isShortcut(view)) {
                mSearch = view;
            }
        }
        if (compact && fromStart > getWidth() / 2 && isShortcut(view)) {
            View action = button != null ? button : view;
            // INVISIBLE preserves the provider's pill geometry and removes both input and
            // accessibility targets, including any clickable children in the wrapper.
            action.setVisibility(INVISIBLE);
            mHidden.add(action);
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount() && group.getVisibility() == VISIBLE; i++) {
                inspect(group.getChildAt(i), left, button);
            }
        }
    }

    private static boolean isShortcut(View view) {
        CharSequence description = view.getContentDescription();
        if (description != null && matches(description.toString())) return true;
        if (view.getId() != NO_ID) {
            try {
                Resources res = view.getResources();
                if (GoogleSearchProvider.PACKAGE.equals(res.getResourcePackageName(view.getId()))) {
                    return matches(res.getResourceEntryName(view.getId()));
                }
            } catch (Resources.NotFoundException ignored) {
                // Remote IDs can be runtime-generated. Leave unknown controls untouched.
            }
        }
        return false;
    }

    private static boolean matches(String name) {
        String s = name.toLowerCase(Locale.ROOT);
        return s.contains("语音") || s.contains("語音") || s.contains("麦克风") || s.contains("麥克風")
                || s.contains("镜头") || s.contains("鏡頭") || s.contains("以图搜图")
                || s.contains("图片搜索") || s.contains("以圖搜尋") || s.contains("相机搜索")
                || s.contains("voice") || s.contains("lens") || s.contains("microphone")
                || s.equals("mic") || s.startsWith("mic_") || s.contains("_mic")
                || s.contains("visual_search") || s.contains("search by image")
                || s.contains("image search") || s.contains("search with your camera");
    }
}
