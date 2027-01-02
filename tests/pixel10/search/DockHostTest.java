package com.android.launcher3.qsb;

import static android.appwidget.AppWidgetManager.*;
import static android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX;
import static com.android.launcher3.qsb.DockPolicyTest.GOOGLE;
import static com.android.launcher3.qsb.DockPolicyTest.provider;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import com.android.launcher3.Launcher;
import com.android.launcher3.R;

/** Runs the real dock and widget policy on the synchronous framework fakes in dock.py. */
public final class DockHostTest {
    private static final Launcher launcher = new Launcher();
    private static GoogleSearchDock dock;

    private static void recreate(boolean pending) {
        var state = new Bundle();
        if (dock != null) {
            dock.savePending(state);
            dock.onDetachedFromWindow();
            assert !AppWidgetHost.latest.active;
        }
        dock = new GoogleSearchDock(launcher);
        if (pending) dock.restorePending(state, launcher.request);
        dock.onAttachedToWindow();
        assert AppWidgetHost.latest.active;
    }

    private static void expectPrompt(int label) {
        assert ((Button) dock.child).label == label && self.hosts.isEmpty();
    }

    private static int bind() {
        expectPrompt(R.string.google_dock_connect);
        dock.child.tap();
        int id = launcher.incoming.getIntExtra(EXTRA_APPWIDGET_ID, -1);
        assert id == AppWidgetHost.lastId && self.hosts.containsKey(id);
        assert launcher.incoming.extras.get(EXTRA_APPWIDGET_PROVIDER).equals(self.current.provider);
        assert launcher.incoming.extras.get(EXTRA_APPWIDGET_PROVIDER_PROFILE).equals(self.current.user);
        assert GoogleSearchDock.handles(launcher.request);
        return id;
    }

    private static void result(int status, Intent data) {
        int code = launcher.request;
        launcher.request = -1; // Launcher resets the request before dispatching the result.
        dock.onResult(code, status, data);
    }

    private static void mounted(int id) {
        assert ((AppWidgetHostView) dock.child).id == id;
        assert ((AppWidgetHostView) dock.child).size.h() == 64;
        assert self.hosts.size() == 1;
    }

    public static void main(String[] args) {
        dock = new GoogleSearchDock(launcher);
        dock.visibility = GoogleSearchDock.GONE;
        dock.onAttachedToWindow();
        assert !AppWidgetHost.latest.active && self.hosts.isEmpty();
        dock.visibility = GoogleSearchDock.VISIBLE;
        dock.onVisibilityChanged(dock, dock.visibility);
        expectPrompt(R.string.google_dock_unavailable);
        self.current = provider(GOOGLE, "SearchWidgetProvider", WIDGET_CATEGORY_SEARCHBOX, 0);
        AppWidgetHost.latest.change();
        assert launcher.request == -1; // No consent dialog until tapped.
        int id = bind();
        dock.child.tap();
        assert id == AppWidgetHost.lastId;
        result(Activity.RESULT_CANCELED, null);

        bind();
        result(Activity.RESULT_OK, new Intent("result").putExtra(EXTRA_APPWIDGET_ID, 990));
        id = bind();
        self.hosts.put(id, provider("wrong", "SearchWidgetProvider", WIDGET_CATEGORY_SEARCHBOX, 0));
        result(Activity.RESULT_OK, null);
        expectPrompt(R.string.google_dock_unavailable);

        dock.child.tap();
        id = bind();
        var pending = new Bundle();
        dock.savePending(pending);
        dock.onDetachedFromWindow();
        dock = new GoogleSearchDock(launcher);
        dock.width = 0;
        dock.restorePending(pending, launcher.request);
        dock.onAttachedToWindow();
        self.hosts.put(id, self.current);
        result(Activity.RESULT_OK, null);
        assert ((AppWidgetHostView) dock.child).size == null;
        dock.width = 900;
        dock.onSizeChanged(900, 192, 0, 0);
        mounted(id);
        assert ((AppWidgetHostView) dock.child).size.w() == 300;
        dock.width = 810;
        dock.onSizeChanged(810, 192, 900, 192);
        assert ((AppWidgetHostView) dock.child).size.w() == 270;
        self.hosts.clear();
        AppWidgetHost.latest.change();
        id = bind();
        recreate(true);
        assert id == AppWidgetHost.lastId;
        self.hosts.put(id, self.current);
        result(Activity.RESULT_OK, null);
        mounted(id);
        AppWidgetHost.latest.change();
        recreate(false);
        mounted(id);

        var search = self.current;
        self.current = null;
        self.hosts.remove(id);
        AppWidgetHost.latest.onAppWidgetRemoved(id);
        expectPrompt(R.string.google_dock_unavailable);
        self.current = search;
        self.allowed = self.fail = true;
        AppWidgetHost.latest.change();
        expectPrompt(R.string.google_dock_unavailable);
        self.fail = false;
        dock.child.tap();
        mounted(AppWidgetHost.lastId);

        // Mandatory configuration goes through an intent sender and may outlive the launcher.
        search.configure = new ComponentName(GOOGLE, "Config");
        self.hosts.clear();
        AppWidgetHost.latest.change();
        expectPrompt(R.string.google_dock_connect);
        dock.child.tap();
        assert GoogleSearchDock.handles(launcher.request);
        recreate(true);
        result(Activity.RESULT_CANCELED, null);
        expectPrompt(R.string.google_dock_connect);

        self.allowed = false;
        id = bind();
        int bindCode = launcher.request;
        self.hosts.put(id, search);
        result(Activity.RESULT_OK, null);
        assert GoogleSearchDock.handles(launcher.request) && launcher.request != bindCode;
        recreate(true);
        dock.onResult(bindCode, Activity.RESULT_CANCELED, null); // stale bind result
        assert dock.child == null && self.hosts.containsKey(id);
        result(Activity.RESULT_OK, null);
        mounted(id);
        System.out.println("PASS dock authorization, cancellation, configuration, recovery and resize");
    }
}
