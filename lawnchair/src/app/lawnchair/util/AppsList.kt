/*
 * Copyright 2021, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.util

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.Handler
import android.os.UserManager
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.android.launcher3.AppFilter
import com.android.launcher3.LauncherAppState
import com.android.launcher3.icons.cache.CacheLookupFlag.Companion.DEFAULT_LOOKUP_FLAG
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.Executors.MODEL_EXECUTOR
import com.android.launcher3.util.SafeCloseable
import java.util.Comparator.comparing
import java.util.Locale

@Composable
fun appsState(
    filter: AppFilter = AppFilter(LocalContext.current),
    comparator: Comparator<App> = appComparator,
): State<List<App>> {
    val context = LocalContext.current
    val appsState = remember { mutableStateOf(emptyList<App>()) }
    DisposableEffect(context) {
        val handler = Handler(MODEL_EXECUTOR.looper)
        var listener: SafeCloseable? = null
        val reload = Runnable {
            val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return@Runnable
            val users = context.getSystemService(UserManager::class.java) ?: return@Runnable
            appsState.value = UserCache.INSTANCE.get(context).userProfiles.asSequence()
                .flatMap { user ->
                    try {
                        if (users.isQuietModeEnabled(user) || !users.isUserUnlocked(user)) {
                            emptyList()
                        } else {
                            launcherApps.getActivityList(null, user)
                        }
                    } catch (e: SecurityException) {
                        // Android 17 can deny a secondary profile's activity list (issue 547643926).
                        Log.w("LC-AppsList", "Profile unavailable", e)
                        emptyList()
                    }
                }
                .filter { filter.shouldShowApp(it.componentName) }
                .map { App(context, it) }
                .sortedWith(comparator)
                .toList()
        }
        // UserCache dispatches and updates its listeners on the model executor.
        handler.post {
            listener = UserCache.INSTANCE.get(context).addUserEventListener { _, _ ->
                appsState.value = emptyList()
                handler.removeCallbacks(reload)
                handler.post(reload)
            }
            reload.run()
        }
        onDispose {
            handler.post {
                listener?.close()
                handler.removeCallbacks(reload)
            }
        }
    }
    return appsState
}

class App(context: Context, private val info: LauncherActivityInfo) {

    val label get() = info.label.toString()
    val icon: Bitmap
    val key = ComponentKey(info.componentName, info.user)

    init {
        val appInfo = AppInfo(context, info, info.user)
        LauncherAppState.getInstance(context).iconCache.getTitleAndIcon(appInfo, DEFAULT_LOOKUP_FLAG)
        icon = appInfo.bitmap.icon
    }

    fun toAppInfo(context: Context): AppInfo {
        return AppInfo(context, info, info.user)
    }
}

val appComparator: Comparator<App> = comparing { it.label.lowercase(Locale.getDefault()) }
