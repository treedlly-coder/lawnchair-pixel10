package com.android.launcher3.model;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;

import com.android.launcher3.LauncherSettings.Favorites;
import com.android.launcher3.provider.LauncherDbUtils.SQLiteTransaction;
import com.android.launcher3.util.GridOccupancy;

/** Moves legacy Dock overflow to new workspace screens in rank order, preserving IDs and children. */
final class DockOverflowMigration {
    private DockOverflowMigration() {}

    static void migrate(SQLiteDatabase db, String table, int slots, int columns, int rows) {
        if (slots <= 0 || columns <= 0 || rows <= 0) return;

        // Same-file restores bypass grid migration. Select by rank, independent of old preferences.
        String overflow = Favorites.CONTAINER + "=" + Favorites.CONTAINER_HOTSEAT
                + " AND (" + Favorites.SCREEN + " >= " + slots
                + " OR " + Favorites.SCREEN + " < 0"
                + " OR " + Favorites.SPANY + " > 1"
                + " OR " + Favorites.SCREEN + " + " + Favorites.SPANX + " > " + slots + ")";
        if (DatabaseUtils.queryNumEntries(db, table, overflow) == 0) return;

        try (SQLiteTransaction t = new SQLiteTransaction(db);
                Cursor items = db.query(table,
                        new String[]{Favorites._ID, Favorites.SPANX, Favorites.SPANY},
                        overflow, null, null, null, Favorites.SCREEN + "," + Favorites._ID)) {
            int screen = (int) DatabaseUtils.longForQuery(db,
                    "SELECT COALESCE(MAX(" + Favorites.SCREEN + "),0) FROM " + table
                            + " WHERE " + Favorites.CONTAINER + "=" + Favorites.CONTAINER_DESKTOP
                            + " AND " + Favorites.SCREEN + " >= 0", null);
            GridOccupancy grid = null;
            int[] position = new int[2];
            while (items.moveToNext()) {
                int spanX = Math.max(1, Math.min(columns, items.getInt(1)));
                int spanY = Math.max(1, Math.min(rows, items.getInt(2)));
                if (grid == null || !grid.findVacantCell(position, spanX, spanY)) {
                    screen++;
                    grid = new GridOccupancy(columns, rows);
                    position[0] = position[1] = 0;
                }
                grid.markCells(position[0], position[1], spanX, spanY, true);
                ContentValues values = new ContentValues();
                values.put(Favorites.CONTAINER, Favorites.CONTAINER_DESKTOP);
                values.put(Favorites.SCREEN, screen);
                values.put(Favorites.CELLX, position[0]);
                values.put(Favorites.CELLY, position[1]);
                values.put(Favorites.SPANX, spanX);
                values.put(Favorites.SPANY, spanY);
                db.update(table, values, Favorites._ID + "=?", new String[]{items.getString(0)});
            }
            t.commit();
        }
    }
}
