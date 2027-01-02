package com.android.launcher3.qsb;

import static android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND;
import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID;
import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_OPTIONS;
import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER;
import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE;
import static android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID;
import static android.appwidget.AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY;
import static android.os.Process.myUserHandle;

import static com.android.launcher3.util.Executors.MAIN_EXECUTOR;
import static com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.util.SizeF;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;

import com.android.launcher3.Launcher;
import com.android.launcher3.LauncherPrefs;
import com.android.launcher3.R;

import java.util.List;

/** Displays the Google app's RemoteViews. No search input, click forwarding or query handling. */
public final class GoogleSearchDock extends FrameLayout {
    private static final String TAG = "GoogleSearchDock";
    // Separate from LauncherWidgetHolder and preview hosts. Only this host's IDs may be reclaimed.
    private static final int HOST_ID = 0x50435342;
    private static final int REQUEST_BIND = 0x5341;
    private static final int REQUEST_CONFIG = 0x5342;
    private static final String BOUND_ID = "google_dock_widget";
    private static final String PENDING_ID = "google_dock_pending_id";
    private static final String PENDING_PROVIDER = "google_dock_pending_provider";

    private final Launcher mLauncher;
    private final AppWidgetManager mManager;
    private final AppWidgetHost mHost;
    private int mPendingId = INVALID_APPWIDGET_ID;
    private ComponentName mPendingProvider;
    private int mGeneration;
    private int mRequest;
    private boolean mListening;
    private AppWidgetHostView mWidget;
    private final Runnable mRefresh = this::refresh;

    public GoogleSearchDock(Launcher launcher) {
        super(launcher);
        mLauncher = launcher;
        mManager = AppWidgetManager.getInstance(launcher);
        mHost = new AppWidgetHost(launcher, HOST_ID) {
            @Override
            protected AppWidgetHostView onCreateView(Context context, int id,
                    AppWidgetProviderInfo widget) {
                return new AppWidgetHostView(context) {
                    @Override
                    public void setPadding(int left, int top, int right, int bottom) {
                        super.setPadding(0, 0, 0, 0);
                    }

                    @Override
                    protected View getErrorView() {
                        return retryButton(R.string.google_dock_unavailable);
                    }
                };
            }

            @Override
            protected void onProvidersChanged() {
                scheduleRefresh();
            }

            @Override
            public void onAppWidgetRemoved(int id) {
                if (mWidget != null && mWidget.getAppWidgetId() == id) scheduleRefresh();
            }
        };
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        scheduleRefresh();
    }

    @Override
    protected void onDetachedFromWindow() {
        ++mGeneration;
        removeCallbacks(mRefresh);
        if (mListening) {
            mListening = false;
            try {
                mHost.stopListening();
            } catch (RuntimeException e) {
                Log.w(TAG, "Widget host already disconnected", e);
            }
        }
        mWidget = null;
        removeAllViews();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            if (!mListening || mWidget == null) scheduleRefresh();
            else post(this::resize);
        }
    }

    @Override
    protected void onVisibilityChanged(View view, int visibility) {
        super.onVisibilityChanged(view, visibility);
        if (view == this && visibility == VISIBLE && (!mListening || getChildCount() == 0)) {
            scheduleRefresh();
        }
    }

    private void scheduleRefresh() {
        if (!isAttachedToWindow()) return;
        removeCallbacks(mRefresh);
        post(mRefresh);
    }

    private void refresh() {
        if (!isAttachedToWindow() || getVisibility() == GONE || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        try {
            if (!mListening) {
                mHost.startListening();
                mListening = true;
            }
        } catch (RuntimeException e) {
            failed(e);
            return;
        }
        // Even a host recreated during consent must listen before the result mounts its view.
        // Do not reclaim the outstanding widget or request a second one while waiting.
        if (mPendingId != INVALID_APPWIDGET_ID) return;
        final int generation = ++mGeneration;
        UI_HELPER_EXECUTOR.execute(() -> {
            try {
                AppWidgetProviderInfo provider = GoogleSearchProvider.select(
                        mManager.getInstalledProvidersForPackage(
                                GoogleSearchProvider.PACKAGE, myUserHandle()), myUserHandle());
                MAIN_EXECUTOR.execute(() -> {
                    if (generation == mGeneration) show(provider, false);
                });
            } catch (RuntimeException e) {
                MAIN_EXECUTOR.execute(() -> {
                    if (generation == mGeneration) failed(e);
                });
            }
        });
    }

    private Bundle options(AppWidgetProviderInfo provider) {
        Bundle options = new Bundle();
        options.putInt(OPTION_APPWIDGET_HOST_CATEGORY, GoogleSearchProvider.category(provider));
        return options;
    }

    private void show(AppWidgetProviderInfo provider, boolean tapped) {
        if (!isAttachedToWindow() || mPendingId != INVALID_APPWIDGET_ID) return;
        ++mGeneration;
        try {
            int saved = LauncherPrefs.getPrefs(mLauncher).getInt(BOUND_ID, INVALID_APPWIDGET_ID);
            AppWidgetProviderInfo existing = null;
            for (int id : mHost.getAppWidgetIds()) {
                AppWidgetProviderInfo actual = id == saved ? mManager.getAppWidgetInfo(id) : null;
                if (GoogleSearchProvider.isSearch(actual, myUserHandle())) {
                    existing = actual;
                } else {
                    // Reclaim interrupted allocations, including a process death during consent.
                    mHost.deleteAppWidgetId(id);
                }
            }
            if (existing != null) {
                if (mWidget == null || mWidget.getAppWidgetId() != saved) mount(saved, existing);
                return;
            }
            if (provider == null) {
                prompt(null);
                return;
            }
            if (!tapped && GoogleSearchProvider.needsConfiguration(provider)) {
                prompt(provider);
                return;
            }
            mPendingId = mHost.allocateAppWidgetId();
            if (mPendingId == INVALID_APPWIDGET_ID) {
                prompt(null);
                return;
            }
            mPendingProvider = provider.provider;
            Bundle opts = options(provider);
            if (mManager.bindAppWidgetIdIfAllowed(
                    mPendingId, myUserHandle(), mPendingProvider, opts)) {
                finishBinding(false);
            } else if (tapped) {
                mRequest = REQUEST_BIND;
                mLauncher.startActivityForResult(new Intent(ACTION_APPWIDGET_BIND)
                        .putExtra(EXTRA_APPWIDGET_ID, mPendingId)
                        .putExtra(EXTRA_APPWIDGET_PROVIDER, mPendingProvider)
                        .putExtra(EXTRA_APPWIDGET_PROVIDER_PROFILE, myUserHandle())
                        .putExtra(EXTRA_APPWIDGET_OPTIONS, opts), REQUEST_BIND);
            } else {
                discardPending();
                prompt(provider);
            }
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    private void finishBinding(boolean configured) {
        AppWidgetProviderInfo bound = mManager.getAppWidgetInfo(mPendingId);
        if (!GoogleSearchProvider.isSearch(bound, myUserHandle())
                || !bound.provider.equals(mPendingProvider)) {
            discardPending();
            prompt(null);
            return;
        }
        if (!configured && GoogleSearchProvider.needsConfiguration(bound)) {
            mRequest = REQUEST_CONFIG;
            mHost.startAppWidgetConfigureActivityForResult(
                    mLauncher, mPendingId, 0, REQUEST_CONFIG, null);
            return;
        }
        int id = mPendingId;
        mPendingId = INVALID_APPWIDGET_ID;
        mPendingProvider = null;
        LauncherPrefs.getPrefs(mLauncher).edit().putInt(BOUND_ID, id).apply();
        if (isAttachedToWindow()) mount(id, bound);
    }

    private void mount(int id, AppWidgetProviderInfo provider) {
        removeAllViews();
        mWidget = mHost.createView(mLauncher, id, provider);
        addView(mWidget, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        resize();
    }

    private void resize() {
        if (mWidget == null || getWidth() <= 0 || getHeight() <= 0) return;
        float density = getResources().getDisplayMetrics().density;
        try {
            mWidget.updateAppWidgetSize(options(mWidget.getAppWidgetInfo()),
                    List.of(new SizeF(getWidth() / density, getHeight() / density)));
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    private Button retryButton(int label) {
        Button button = new Button(mLauncher);
        button.setText(label);
        button.setOnClickListener(v -> {
            mWidget = null;
            scheduleRefresh();
        });
        return button;
    }

    private void prompt(AppWidgetProviderInfo provider) {
        mWidget = null;
        removeAllViews();
        Button button = retryButton(provider == null
                ? R.string.google_dock_unavailable : R.string.google_dock_connect);
        if (provider != null) button.setOnClickListener(v -> show(provider, true));
        addView(button, new LayoutParams(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private void failed(RuntimeException e) {
        Log.w(TAG, "Google search widget unavailable", e);
        discardPending();
        prompt(null);
    }

    private void discardPending() {
        int id = mPendingId;
        mPendingId = INVALID_APPWIDGET_ID;
        mPendingProvider = null;
        if (id == INVALID_APPWIDGET_ID) return;
        try {
            mHost.deleteAppWidgetId(id);
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot release unused widget ID", e);
        }
    }

    public static boolean handles(int request) {
        return request == REQUEST_BIND || request == REQUEST_CONFIG;
    }

    public void onResult(int request, int result, Intent data) {
        if (mPendingId == INVALID_APPWIDGET_ID || request != mRequest) return;
        try {
            if (result != Activity.RESULT_OK || (data != null
                    && data.getIntExtra(EXTRA_APPWIDGET_ID, mPendingId) != mPendingId)) {
                discardPending();
                scheduleRefresh();
                return;
            }
            finishBinding(request == REQUEST_CONFIG);
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    public void savePending(Bundle state) {
        if (mPendingId == INVALID_APPWIDGET_ID) return;
        state.putInt(PENDING_ID, mPendingId);
        state.putParcelable(PENDING_PROVIDER, mPendingProvider);
    }

    public void restorePending(Bundle state, int request) {
        if (!handles(request)) return;
        mRequest = request;
        mPendingId = state.getInt(PENDING_ID, INVALID_APPWIDGET_ID);
        mPendingProvider = state.getParcelable(PENDING_PROVIDER, ComponentName.class);
    }
}
