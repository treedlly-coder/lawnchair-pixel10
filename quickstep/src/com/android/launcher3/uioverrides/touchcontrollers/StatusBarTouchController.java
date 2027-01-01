/*
 * Copyright (C) 2018 The Android Open Source Project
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
package com.android.launcher3.uioverrides.touchcontrollers;

import static android.view.MotionEvent.ACTION_CANCEL;
import static android.view.MotionEvent.ACTION_DOWN;
import static android.view.MotionEvent.ACTION_MOVE;
import static android.view.MotionEvent.ACTION_UP;

import static com.android.launcher3.MotionEventsUtils.isTrackpadScroll;
import static com.android.launcher3.Utilities.shouldEnableMouseInteractionChanges;
import static com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_SWIPE_DOWN_WORKSPACE_NOTISHADE_OPEN;

import android.graphics.PointF;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.android.launcher3.AbstractFloatingView;
import com.android.launcher3.BaseActivity;
import com.android.launcher3.DeviceProfile;
import com.android.launcher3.Launcher;
import com.android.launcher3.util.TouchController;
import com.android.quickstep.SystemUiProxy;
import com.android.quickstep.util.CachedEventDispatcher;

import java.util.function.Supplier;

/** Forward the full Android 17 touch stream to SystemUI after a downward swipe. */
public class StatusBarTouchController implements TouchController {

    private final BaseActivity mLauncher;
    private final SystemUiProxy mSystemUiProxy;
    private final float mTouchSlop;
    private int mLastAction;
    private final SparseArray<PointF> mDownEvents;
    private final Supplier<Boolean> mIsEnabledCheck;
    private final CachedEventDispatcher mEventDispatcher;

    /* If {@code false}, this controller should not handle the input {@link MotionEvent}.*/
    private boolean mCanIntercept;

    public StatusBarTouchController(BaseActivity l, Supplier<Boolean> isEnabledCheck) {
        mLauncher = l;
        mSystemUiProxy = SystemUiProxy.INSTANCE.get(mLauncher);
        // Guard against TAPs by increasing the touch slop.
        mTouchSlop = 2 * ViewConfiguration.get(l).getScaledTouchSlop();
        mDownEvents = new SparseArray<>();
        mIsEnabledCheck = isEnabledCheck;
        mEventDispatcher = new CachedEventDispatcher();
    }

    private void clearEventDispatcher() {
        mEventDispatcher.setConsumer(ev -> { });
        mEventDispatcher.clearConsumer();
    }

    @Override
    public String dump() {
        return "mCanIntercept:" + mCanIntercept
                + " , mLastAction:" + MotionEvent.actionToString(mLastAction)
                + " , mSysUiProxy available:" + SystemUiProxy.INSTANCE.get(mLauncher).isActive();
    }

    private void dispatchTouchEvent(MotionEvent ev) {
        mLastAction = ev.getActionMasked();
        mSystemUiProxy.onStatusBarTouchEvent(ev);
    }

    @Override
    public final boolean onControllerInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        int idx = ev.getActionIndex();
        int pid = ev.getPointerId(idx);
        if (action == ACTION_DOWN) {
            clearEventDispatcher();
            mDownEvents.clear();
            mCanIntercept = canInterceptTouch(ev);
        }
        if (!mCanIntercept) return false;
        if (action == ACTION_UP || action == ACTION_CANCEL) {
            clearEventDispatcher();
            return false;
        }
        if (action == ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            mDownEvents.put(pid, new PointF(ev.getX(idx), ev.getY(idx)));
        }
        mEventDispatcher.dispatchEvent(ev);
        if (action == ACTION_MOVE && mDownEvents.contains(pid)) {
            float dy = ev.getY(idx) - mDownEvents.get(pid).y;
            float dx = ev.getX(idx) - mDownEvents.get(pid).x;
            if (dy > mTouchSlop && dy > Math.abs(dx) && ev.getPointerCount() == 1) {
                mEventDispatcher.setConsumer(this::dispatchTouchEvent);
                return true;
            }
            if (Math.abs(dx) > mTouchSlop) {
                mCanIntercept = false;
                clearEventDispatcher();
            }
        }
        return false;
    }

    @Override
    public final boolean onControllerTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        mEventDispatcher.dispatchEvent(ev);
        if (action == ACTION_UP || action == ACTION_CANCEL) {
            mLauncher.getStatsLogManager().logger()
                    .log(LAUNCHER_SWIPE_DOWN_WORKSPACE_NOTISHADE_OPEN);
            clearEventDispatcher();
        }
        return true;
    }

    private boolean canInterceptTouch(MotionEvent ev) {
        if (!mSystemUiProxy.isActive()) return false;
        if (mLauncher instanceof Launcher launcher && launcher.getWorkspace() != null
                && launcher.getWorkspace().isTouchOnFolderCover(ev)) {
            return false;
        }
        if (isTrackpadScroll(ev) || !mIsEnabledCheck.get()
                || AbstractFloatingView.getTopOpenViewWithType(mLauncher,
                AbstractFloatingView.TYPE_STATUS_BAR_SWIPE_DOWN_DISALLOW) != null || (
                shouldEnableMouseInteractionChanges(mLauncher.asContext())
                        && ev.getSource() == InputDevice.SOURCE_MOUSE)) {
            return false;
        } else {
            // For NORMAL state, only listen if the event originated above the navbar height
            DeviceProfile dp = mLauncher.getDeviceProfile();
            if (ev.getY() > (mLauncher.getDragLayer().getHeight() - dp.getInsets().bottom)) {
                return false;
            }
        }
        return true;
    }
}
