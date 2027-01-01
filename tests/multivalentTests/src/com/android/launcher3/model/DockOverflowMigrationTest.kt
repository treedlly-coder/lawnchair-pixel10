package com.android.launcher3.model

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.LauncherSettings.Favorites
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class DockOverflowMigrationTest {
    @Test
    fun legacyRowsAndPagesMoveOnceWithoutReplacingTheWorkspace() {
        SQLiteDatabase.create(null).use { db ->
            val table = Favorites.TABLE_NAME
            val dock = Favorites.CONTAINER_HOTSEAT
            val workspace = Favorites.CONTAINER_DESKTOP
            Favorites.addTableToDb(db, 0L, false)
            fun put(id: Int, parent: Int, rank: Int, width: Int = 1, height: Int = 1) {
                db.execSQL(
                    "INSERT INTO $table (_id,container,screen,cellX,cellY,spanX,spanY) " +
                        "VALUES ($id,$parent,$rank,0,0,$width,$height)"
                )
            }
            put(1, workspace, 6)
            put(2, dock, 0)
            put(3, dock, 2)
            put(4, dock, 3)
            put(5, 4, 0) // folder child
            put(6, dock, 4, 2, 1)
            put(7, dock, 6, 2, 2)
            put(8, dock, 7)
            repeat(2) { DockOverflowMigration.migrate(db, table, 3, 2, 2) }

            val positions = mutableListOf<String>()
            db.rawQuery("SELECT container,screen,cellX,cellY FROM $table ORDER BY _id", null).use {
                while (it.moveToNext()) {
                    positions += (0..3).joinToString(",") { column -> it.getInt(column).toString() }
                }
            }
            assertEquals(
                listOf(
                    "$workspace,6,0,0",
                    "$dock,0,0,0",
                    "$dock,2,0,0",
                    "$workspace,7,0,0",
                    "4,0,0,0",
                    "$workspace,7,0,1",
                    "$workspace,8,0,0",
                    "$workspace,9,0,0",
                ),
                positions,
            )
        }
    }
}
