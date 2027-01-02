/*
 * Copyright (C) 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modifications copyright 2025, Lawnchair
 */

package com.android.launcher3.qsb;

import android.app.SearchManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

/** Resolves legacy workspace search entries only. It never owns the dedicated dock host. */
public final class WorkspaceSearchWidget {
    private WorkspaceSearchWidget() {}

    @WorkerThread
    @Nullable
    public static ComponentName getSearchComponentName(Context context) {
        String pkg = Settings.Secure.getString(context.getContentResolver(), "selected_search_engine");
        if (pkg == null) {
            SearchManager search = context.getSystemService(SearchManager.class);
            ComponentName global = search == null ? null : search.getGlobalSearchActivity();
            if (global == null) return null;
            pkg = global.getPackageName();
        }
        ComponentName fallback = null;
        for (AppWidgetProviderInfo info : AppWidgetManager.getInstance(context)
                .getInstalledProvidersForPackage(pkg, null)) {
            if (info.configure != null || !pkg.equals(info.provider.getPackageName())) continue;
            if ((info.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX) != 0) {
                return info.provider;
            }
            if (fallback == null) fallback = info.provider;
        }
        // An uninstalled provider can be matched later, after a package change.
        return fallback == null ? new ComponentName(pkg, pkg) : fallback;
    }
}
