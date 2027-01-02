package com.android.launcher3.allapps;

import android.os.Process;

import com.android.launcher3.allapps.AlphabeticalAppsList.FastScrollSectionInfo;
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem;
import com.android.launcher3.model.data.AppInfo;

import java.util.List;
import java.util.Map;

/** Fixed slots in the personal drawer, after visibility, profile and folder filtering. */
final class PersonalDrawerOrder {
    private static final int DEEPAL = 5;
    private static final Map<String, Integer> SLOTS = Map.of(
            "com.autonavi.minimap", 0,
            "com.brave.browser", 1,
            "com.dianping.v1", 2,
            "com.taobao.taobao", 3,
            "com.jingdong.app.mall", 4,
            "deepal.com.cn.app", DEEPAL,
            "com.eg.android.AlipayGphone", 6,
            "com.google.android.apps.messaging", 7);

    private PersonalDrawerOrder() {}

    static void arrange(List<AdapterItem> items, int columns, List<FastScrollSectionInfo> sections) {
        if (items.isEmpty()) return;
        AdapterItem[] pins = new AdapterItem[SLOTS.size()];
        // Pin only the first visible launcher activity. Never remove a secondary activity or clone.
        for (AdapterItem item : items) {
            AppInfo app = item.itemInfo;
            if (app == null || !Process.myUserHandle().equals(app.user)) continue;
            String pkg = app.getTargetPackage();
            Integer slot = pkg == null ? null : SLOTS.get(pkg);
            if (slot != null && pins[slot] == null) pins[slot] = item;
        }

        // A folder counts as one cell. Keep the unpinned order, and collapse absent pins.
        int head = 0;
        for (int i = 0; i < DEEPAL; i++) {
            if (pins[i] != null) {
                items.remove(pins[i]);
                items.add(head++, pins[i]);
            }
        }
        int end = items.size();
        for (int i = pins.length - 1; i > DEEPAL; i--) {
            if (pins[i] != null) {
                items.remove(pins[i]);
                items.add(--end, pins[i]);
            }
        }
        if (pins[DEEPAL] != null) {
            items.remove(pins[DEEPAL]);
            // In a short list, keep the two final slots and use the last available middle cell.
            int index = columns > 0 ? Math.min(5 * columns - 1, end - 1) : end - 1;
            items.add(Math.max(head, index), pins[DEEPAL]);
        }

        // Index actual adapter positions. Pinned letters must not split or duplicate A-Z groups.
        if (head > 0 || items.get(0).itemInfo == null || items.get(0) == pins[DEEPAL]) {
            sections.add(new FastScrollSectionInfo("★", 0));
        }
        String previous = null;
        for (int i = head; i < end; i++) {
            AdapterItem item = items.get(i);
            if (item == pins[DEEPAL] || item.itemInfo == null) continue;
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
