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

package app.lawnchair.gestures.handlers

import android.accessibilityservice.AccessibilityService
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.util.requireSystemService
import app.lawnchair.views.ComposeBottomSheet
import com.android.launcher3.R
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class SleepGestureHandler(context: Context) : GestureHandler(context) {

    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        when (PreferenceManager2.getInstance(context).sleepMode.get().first()) {
            SleepMode.AUTO, SleepMode.ROOT -> {
                if (!tryLockWithRoot()) lockWithAccessibility(launcher)
            }
            SleepMode.ACCESSIBILITY -> lockWithAccessibility(launcher)
            SleepMode.DEVICE_ADMIN -> SleepMethodDeviceAdmin(context).sleep(launcher)
        }
    }

    private suspend fun tryLockWithRoot(): Boolean = withContext(Dispatchers.IO) {
        try {
            val shell = Shell.getShell()
            // The launcher may have been destroyed while waiting for root authorization.
            ensureActive()
            // A delayed or repeated power toggle could wake the device again.
            shell.isRoot && shell.newJob().add("input keyevent ${KeyEvent.KEYCODE_SLEEP}").exec().isSuccess
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SleepGestureHandler", "Unable to lock with root", e)
            false
        }
    }

    private fun lockWithAccessibility(launcher: LawnchairLauncher) {
        GestureWithAccessibilityHandler.onTrigger(
            launcher,
            R.string.sleep_a11y_hint,
            AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
        )
    }
}

class SleepMethodDeviceAdmin(private val context: Context) {
    fun sleep(launcher: LawnchairLauncher) {
        val devicePolicyManager: DevicePolicyManager = context.requireSystemService()
        if (!devicePolicyManager.isAdminActive(ComponentName(context, SleepDeviceAdmin::class.java))) {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(
                    DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    ComponentName(context, SleepDeviceAdmin::class.java),
                )
                .putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    launcher.getString(R.string.dt2s_admin_hint),
                )
            ComposeBottomSheet.show(launcher) {
                ServiceWarningDialog(
                    title = R.string.dt2s_admin_hint_title,
                    action = R.string.dt2s_admin_hint,
                    settingsIntent = intent,
                ) { close(true) }
            }
            return
        }
        devicePolicyManager.lockNow()
    }

    class SleepDeviceAdmin : DeviceAdminReceiver() {

        override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
            return context.getString(R.string.dt2s_admin_warning)
        }
    }
}
