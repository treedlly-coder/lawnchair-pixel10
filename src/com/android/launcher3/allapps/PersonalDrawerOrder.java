package com.android.launcher3.allapps;

import android.os.Process;

import com.android.launcher3.allapps.AlphabeticalAppsList.FastScrollSectionInfo;
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem;
import com.android.launcher3.model.data.AppInfo;

import java.util.List;
import java.util.Map;

/** Fixed slots in the personal drawer, after visibility, profile and folder filtering. */
final class PersonalDrawerOrder {
    private static final int STEAM = 5;
    private static final int DEEPAL = 8;
    private static final Map<String, Integer> SLOTS = Map.ofEntries(
            Map.entry("com.autonavi.minimap", 0),
            Map.entry("com.brave.browser", 1),
            Map.entry("com.dianping.v1", 2),
            Map.entry("com.taobao.taobao", 3),
            Map.entry("com.jingdong.app.mall", 4),
            Map.entry("com.valvesoftware.android.steam.community", STEAM),
            Map.entry("com.nintendo.znca", 6),
            Map.entry("com.microsoft.xboxone.smartglass", 7),
            Map.entry("deepal.com.cn.app", DEEPAL),
            Map.entry("com.eg.android.AlipayGphone", 9),
            Map.entry("com.google.android.apps.messaging", 10));

    private PersonalDrawerOrder() {}

    private static Integer slotFor(AppInfo app) {
        String pkg = app.getTargetPackage();
        return pkg == null ? null : SLOTS.get(pkg);
    }

    static void arrange(List<AdapterItem> items, int columns, List<FastScrollSectionInfo> sections) {
        if (items.isEmpty()) return;
        AdapterItem[] pins = new AdapterItem[SLOTS.size()];
        // Pin only the first visible launcher activity. Never remove a secondary activity or clone.
        for (AdapterItem item : items) {
            AppInfo app = item.itemInfo;
            if (app == null || !Process.myUserHandle().equals(app.user)) continue;
            Integer slot = slotFor(app);
            if (slot != null && pins[slot] == null) pins[slot] = item;
        }

        // Remove all pins before computing positions. A folder counts as one ordinary cell.
        for (AdapterItem pin : pins) {
            if (pin != null) items.remove(pin);
        }
        int head = 0;
        for (int i = 0; i < STEAM; i++) {
            if (pins[i] != null) items.add(head++, pins[i]);
        }

        // Anchor to the actual row even if a first-row app or another game is hidden.
        // On narrow grids, any overflow from the first five continues after the games.
        for (int i = STEAM; i < DEEPAL; i++) {
            if (pins[i] != null) {
                int position = columns > 0 ? columns + (i - STEAM) : head++;
                items.add(Math.min(position, items.size()), pins[i]);
            }
        }
        if (pins[DEEPAL] != null) {
            int index = columns >= 3 ? Math.min(5 * columns - 1, items.size()) : items.size();
            items.add(index, pins[DEEPAL]);
        }
        int end = items.size();
        for (int i = DEEPAL + 1; i < pins.length; i++) {
            if (pins[i] != null) items.add(pins[i]);
        }

        // Only the pinned instance is outside the A-Z groups, even for multi-activity apps.
        String previous = null;
        for (int i = 0; i < end; i++) {
            AdapterItem item = items.get(i);
            Integer slot = item.itemInfo == null ? null : slotFor(item.itemInfo);
            if (item.itemInfo == null || (slot != null && item == pins[slot])) {
                if (i == 0) sections.add(new FastScrollSectionInfo("★", 0));
                continue;
            }
            String section = item.itemInfo.sectionName;
            if (!section.equals(previous)) {
                sections.add(new FastScrollSectionInfo(section, i));
                previous = section;
            }
        }
        if (end < items.size()) {
            sections.add(new FastScrollSectionInfo("↓", end));
        }
    }
}
