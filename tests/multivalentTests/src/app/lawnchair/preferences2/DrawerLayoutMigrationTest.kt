package app.lawnchair.preferences2

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import app.lawnchair.gestures.config.GestureHandlerConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DrawerLayoutMigrationTest {
    @Test
    fun removeObsoleteLayoutAndRestoreOnlyTheDisabledSwipe() = runBlocking {
        val enabled = booleanPreferencesKey("enable_lawn_deck")
        val visible = booleanPreferencesKey("show_deck_layout")
        val swipe = stringPreferencesKey("swipe_up_gesture_handler")
        val other = stringPreferencesKey("double_tap_gesture_handler")
        val noOp = GestureHandlerConfig.toString(GestureHandlerConfig.NoOp)
        val custom = GestureHandlerConfig.toString(GestureHandlerConfig.OpenNotifications)
        val migration = DrawerLayoutMigration

        for (active in listOf(null, false, true)) {
            for (showSetting in listOf(null, false, true)) {
                for (action in listOf(null, noOp, custom)) {
                    val before = mutablePreferencesOf(other to custom)
                    if (active != null) before[enabled] = active
                    if (showSetting != null) before[visible] = showSetting
                    if (action != null) before[swipe] = action

                    assertEquals(active != null || showSetting != null, migration.shouldMigrate(before))
                    val after = migration.migrate(before)
                    val expected = if (active == true && action == noOp) null else action
                    assertEquals(expected, after[swipe])
                    assertEquals(custom, after[other])
                    assertFalse(migration.shouldMigrate(after))
                    assertEquals(after, migration.migrate(after))
                }
            }
        }
    }
}
