package com.android.launcher3.qsb;

import static android.appwidget.AppWidgetProviderInfo.*;

import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.os.UserHandle;

import java.util.List;

public final class DockPolicyTest {
    static final String GOOGLE = "com.google.android.googlequicksearchbox";
    static final UserHandle OWNER = new UserHandle(0);

    static AppWidgetProviderInfo provider(String pkg, String suffix, int cat, int profile) {
        var widget = new AppWidgetProviderInfo();
        widget.provider = new ComponentName(pkg, pkg + "." + suffix);
        widget.widgetCategory = cat;
        widget.user = new UserHandle(profile);
        return widget;
    }

    public static void main(String[] args) {
        var weather = provider(GOOGLE, "WeatherWidgetProvider", WIDGET_CATEGORY_HOME_SCREEN, 0);
        var work = provider(GOOGLE, "SearchWidgetProvider", WIDGET_CATEGORY_SEARCHBOX, 11);
        var other = provider("test.search", "SearchWidgetProvider", WIDGET_CATEGORY_SEARCHBOX, 0);
        var legacy = provider(GOOGLE, "SearchWidgetProvider", WIDGET_CATEGORY_HOME_SCREEN, 0);
        var box = provider(GOOGLE, "SearchBox", WIDGET_CATEGORY_SEARCHBOX | WIDGET_CATEGORY_HOME_SCREEN, 0);
        var configured = provider(GOOGLE, "ConfigBox", WIDGET_CATEGORY_SEARCHBOX, 0);
        configured.configure = new ComponentName(GOOGLE, "Config");
        assert GoogleSearchProvider.select(List.of(weather, work, other), OWNER) == null;
        assert GoogleSearchProvider.select(List.of(weather, legacy), OWNER) == legacy;
        assert GoogleSearchProvider.select(List.of(legacy, configured, box), OWNER) == box;
        assert GoogleSearchProvider.category(legacy) == WIDGET_CATEGORY_HOME_SCREEN;
        assert GoogleSearchProvider.category(box) == WIDGET_CATEGORY_SEARCHBOX;
        assert GoogleSearchProvider.needsConfiguration(configured);
        configured.widgetFeatures = WIDGET_FEATURE_CONFIGURATION_OPTIONAL;
        assert GoogleSearchProvider.needsConfiguration(configured);
        configured.widgetFeatures |= WIDGET_FEATURE_RECONFIGURABLE;
        assert !GoogleSearchProvider.needsConfiguration(configured);
        assert !GoogleSearchProvider.needsConfiguration(box);
        assert !GoogleSearchProvider.isSearch(null, OWNER);
        System.out.println("PASS Google dock provider, profile, widget categories and configuration");
    }
}
