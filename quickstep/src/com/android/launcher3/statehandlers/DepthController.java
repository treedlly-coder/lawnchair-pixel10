/*
 * Copyright (C) 2020 The Android Open Source Project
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
 */

package com.android.launcher3.statehandlers;

import static com.android.app.animation.Interpolators.LINEAR;
import static com.android.launcher3.states.StateAnimationConfig.ANIM_DEPTH;
import static com.android.launcher3.states.StateAnimationConfig.SKIP_DEPTH_CONTROLLER;
import static com.android.launcher3.util.MultiPropertyFactory.MULTI_PROPERTY_VALUE;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.view.View;

import androidx.annotation.VisibleForTesting;

import com.android.launcher3.BaseActivity;
import com.android.launcher3.LauncherState;
import com.android.launcher3.anim.PendingAnimation;
import com.android.launcher3.statemanager.StateManager.StateHandler;
import com.android.launcher3.states.StateAnimationConfig;
import com.android.launcher3.uioverrides.QuickstepLauncher;
import com.android.quickstep.util.BaseDepthControllerImpl;

import java.io.PrintWriter;

import app.lawnchair.preferences2.PreferenceCacheExtensionsKt;
import app.lawnchair.preferences2.PreferenceManager2;

/**
 * Controls wallpaper zoom while Launcher is visible.
 */
public class DepthController extends BaseDepthControllerImpl implements StateHandler<LauncherState>,
        BaseActivity.MultiWindowModeChangedListener {
    // Workaround for animating the depth when multiwindow mode changes.
    private boolean mIgnoreStateChangesDuringMultiWindowAnimation = false;

    private final boolean mEnableDepth;
    private View mAttachedRoot;
    private final View.OnAttachStateChangeListener mOnAttachListener =
            new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View view) {
                    applyWallpaperZoom();
                }

                @Override
                public void onViewDetachedFromWindow(View view) { }
            };

    public DepthController(QuickstepLauncher launcher) {
        this(launcher, PreferenceCacheExtensionsKt.firstCached(
                PreferenceManager2.getInstance(launcher).getWallpaperDepthEffect()));
    }

    @VisibleForTesting
    DepthController(QuickstepLauncher launcher, boolean enableDepth) {
        super(launcher);
        mEnableDepth = enableDepth;
    }

    public void setActivityStarted(boolean started) {
        dispose();
        if (!started || !mEnableDepth) return;
        mAttachedRoot = mLauncher.getRootView();
        if (mAttachedRoot != null) {
            mAttachedRoot.addOnAttachStateChangeListener(mOnAttachListener);
            if (mAttachedRoot.isAttachedToWindow()) applyWallpaperZoom();
        }
    }

    public void dispose() {
        if (mAttachedRoot != null) {
            mAttachedRoot.removeOnAttachStateChangeListener(mOnAttachListener);
            mAttachedRoot = null;
        }
    }

    @Override
    public void setState(LauncherState toState) {
        if (!mIgnoreStateChangesDuringMultiWindowAnimation) {
            stateDepth.setValue(toState.getDepth(mLauncher));
        }
    }

    @Override
    public void setStateWithAnimation(LauncherState toState, StateAnimationConfig config,
            PendingAnimation animation) {
        if (config.hasAnimationFlag(SKIP_DEPTH_CONTROLLER)
                || mIgnoreStateChangesDuringMultiWindowAnimation) {
            return;
        }

        float toDepth = toState.getDepth(mLauncher);
        animation.setFloat(stateDepth, MULTI_PROPERTY_VALUE, toDepth,
                config.getInterpolator(ANIM_DEPTH, LINEAR));
    }

    @Override
    protected void applyWallpaperZoom() {
        if (!mEnableDepth) return;
        try {
            super.applyWallpaperZoom();
        } catch (RuntimeException | LinkageError ignored) {
            // The window token can become invalid while detaching. Some builds hide the zoom API.
        }
    }

    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        mIgnoreStateChangesDuringMultiWindowAnimation = true;

        ObjectAnimator mwAnimation = ObjectAnimator.ofFloat(stateDepth, MULTI_PROPERTY_VALUE,
                mLauncher.getStateManager().getState().getDepth(mLauncher, isInMultiWindowMode))
                .setDuration(300);
        mwAnimation.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                mIgnoreStateChangesDuringMultiWindowAnimation = false;
            }
        });
        mwAnimation.setAutoCancel(true);
        mwAnimation.start();
    }

    public void dump(String prefix, PrintWriter writer) {
        writer.println(prefix + "DepthController");
        writer.println(prefix + "\tmStateDepth=" + stateDepth.getValue());
        writer.println(prefix + "\tmWidgetDepth=" + widgetDepth.getValue());
        writer.println(prefix + "\tmIgnoreStateChangesDuringMultiWindowAnimation="
                + mIgnoreStateChangesDuringMultiWindowAnimation);
    }
}
