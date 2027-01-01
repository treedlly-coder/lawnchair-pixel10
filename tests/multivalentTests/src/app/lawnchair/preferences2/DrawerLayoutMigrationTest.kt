package app.lawnchair.preferences2

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DrawerLayoutMigrationTest {
    @Test
    fun removeObsoleteLayoutAndPreserveUnrelatedSettings() = runBlocking {
        val enabled = booleanPreferencesKey("enable_lawn_deck")
        val visible = booleanPreferencesKey("show_deck_layout")
        val other = stringPreferencesKey("other_setting")
        val migration = DrawerLayoutMigration

        for (active in listOf(null, false, true)) {
            for (showSetting in listOf(null, false, true)) {
                val before = mutablePreferencesOf(other to "untouched")
                if (active != null) before[enabled] = active
                if (showSetting != null) before[visible] = showSetting

                assertEquals(active != null || showSetting != null, migration.shouldMigrate(before))
                val after = migration.migrate(before)
                assertEquals("untouched", after[other])
                assertFalse(migration.shouldMigrate(after))
                assertEquals(after, migration.migrate(after))
            }
        }
    }
}
