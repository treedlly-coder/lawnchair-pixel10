package com.android.launcher3.qsb;

import static android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN;
import static android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX;
import static android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL;
import static android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE;

import android.appwidget.AppWidgetProviderInfo;
import android.os.UserHandle;

import java.util.List;

/** Never substitute another Google widget (e.g. weather) or the default web search app. */
final class GoogleSearchProvider {
    static final String PACKAGE = "com.google.android.googlequicksearchbox";

    private GoogleSearchProvider() {}

    static AppWidgetProviderInfo select(List<AppWidgetProviderInfo> providers, UserHandle user) {
        AppWidgetProviderInfo best = null;
        int bestRank = 0;
        for (AppWidgetProviderInfo widget : providers) {
            if (!isSearch(widget, user)) continue;
            int rank = (category(widget) == WIDGET_CATEGORY_SEARCHBOX ? 3 : 1)
                    + (needsConfiguration(widget) ? 0 : 1);
            if (rank > bestRank) {
                bestRank = rank;
                best = widget;
            }
        }
        return best;
    }

    static boolean isSearch(AppWidgetProviderInfo widget, UserHandle user) {
        if (widget == null || widget.provider == null
                || !PACKAGE.equals(widget.provider.getPackageName())
                || !user.equals(widget.getProfile())) return false;
        if ((widget.widgetCategory & WIDGET_CATEGORY_SEARCHBOX) != 0) return true;
        // Some Google app builds expose the regular SearchWidgetProvider only on HOME_SCREEN.
        return (widget.widgetCategory & WIDGET_CATEGORY_HOME_SCREEN) != 0
                && widget.provider.getClassName().endsWith(".SearchWidgetProvider");
    }

    static int category(AppWidgetProviderInfo widget) {
        return (widget.widgetCategory & WIDGET_CATEGORY_SEARCHBOX) != 0
                ? WIDGET_CATEGORY_SEARCHBOX : WIDGET_CATEGORY_HOME_SCREEN;
    }

    static boolean needsConfiguration(AppWidgetProviderInfo widget) {
        int optional = WIDGET_FEATURE_CONFIGURATION_OPTIONAL | WIDGET_FEATURE_RECONFIGURABLE;
        return widget.configure != null && (widget.widgetFeatures & optional) != optional;
    }
}
