/*
 * Copyright (c) 2005-2008, The Android Open Source Project
 * Copyright (c) 2024, Lawnchair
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
 * Modified for the Pixel 10 build. Retains the framework-16 implementation
 * without the Android 10 through 15 compatibility inheritance chain.
 */

package app.lawnchair.compatlib;

import android.app.Activity;
import android.app.ActivityManager;
import android.window.TaskSnapshot;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.List;

public interface ActivityManagerCompat {
    int NUM_RECENT_ACTIVITIES_REQUEST = 3;

    void invalidateHomeTaskSnapshot(final Activity homeActivity);

    @Nullable
    TaskSnapshot getTaskSnapshot(int taskId, boolean isLowResolution, boolean takeSnapshotIfNeeded);

    @Nullable
    ActivityManager.RunningTaskInfo getRunningTask(boolean filterOnlyVisibleRecents);

    @NonNull
    List<ActivityManager.RunningTaskInfo> getRunningTasks(boolean filterOnlyVisibleRecents);

    @NonNull
    List<ActivityManager.RecentTaskInfo> getRecentTasks(int numTasks, int userId);
}
