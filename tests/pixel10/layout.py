"""Run the real personal drawer and no-label folder geometry against host-side fixtures."""
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'src/com/android/launcher3'
FIXTURES = {
    'android.os.Process': 'class Process { public static Integer myUserHandle() { return 0; } }',
    'com.android.launcher3.model.data.AppInfo': '''class AppInfo {
        public final Integer user;
        public final String pkg, sectionName;
        public AppInfo(String p, String s, int u) { user=u; pkg=p; sectionName=s; }
        public String getTargetPackage() { return pkg; }
    }''',
    'com.android.launcher3.allapps.BaseAllAppsAdapter': '''class BaseAllAppsAdapter {
        public static class AdapterItem {
            public com.android.launcher3.model.data.AppInfo itemInfo;
        }
    }''',
    'com.android.launcher3.allapps.AlphabeticalAppsList': '''class AlphabeticalAppsList {
        public record FastScrollSectionInfo(CharSequence sectionName, int position) {}
    }''',
}
CASE = '''
package com.android.launcher3.allapps;
import java.util.*;
import com.android.launcher3.folder.CompactFolderGrid;
import com.android.launcher3.model.data.AppInfo;
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem;
import com.android.launcher3.allapps.AlphabeticalAppsList.FastScrollSectionInfo;

class LayoutTests {
    static final String[] ids = {"com.autonavi.minimap", "com.brave.browser", "com.dianping.v1",
        "com.taobao.taobao", "com.jingdong.app.mall", "deepal.com.cn.app",
        "com.eg.android.AlipayGphone", "com.google.android.apps.messaging"};

    static AdapterItem app(String pkg, String section, int user) {
        AdapterItem item = new AdapterItem();
        item.itemInfo = new AppInfo(pkg, section, user);
        return item;
    }

    static void drawer(int mask, int columns, int others) {
        ArrayList<AdapterItem> items = new ArrayList<>();
        AdapterItem[] pins = new AdapterItem[ids.length];
        // Include a folder, a work user, a second launcher activity, and a near match.
        if (others > 0) items.add(new AdapterItem());
        items.add(app(ids[0], "A", 10));
        for (int i=ids.length-1; i>=0; i--) {
            if ((mask & (1<<i)) != 0) {
                pins[i] = app(ids[i], "B", 0);
                items.add(pins[i]);
            }
        }
        if (pins[1]!=null) items.add(app(ids[1],"B",0));
        for (int i=0;i<others;i++) items.add(app("other."+i,i<22 ? "C":"D",0));
        items.add(app(ids[7]+".test","Z",0));
        var before = List.copyOf(items);
        var sections = new ArrayList<FastScrollSectionInfo>();
        PersonalDrawerOrder.arrange(items,columns,sections);
        assert items.size()==before.size() && new HashSet<>(items).containsAll(before);
        int first=0, end=items.size();
        for (int i=0;i<5;i++) if (pins[i]!=null) assert items.get(first++)==pins[i];
        for (int i=7;i>5;i--) if (pins[i]!=null) assert items.get(--end)==pins[i];
        if (pins[5]!=null) {
            int slot=columns>0 ? Math.max(first,Math.min(end-1,5*columns-1)) : end-1;
            assert items.get(slot)==pins[5];
        }
        var ordinary = new ArrayList<>(before);
        ordinary.removeAll(Arrays.asList(pins));
        int last=-1;
        var seen = new HashSet<CharSequence>();
        for (var section:sections) {
            int pos = section.position();
            assert pos>last && pos<items.size() && seen.add(section.sectionName());
            last=pos;
            if ("★".equals(section.sectionName())) assert pos==0;
            else if ("↓".equals(section.sectionName())) assert pos==end;
            else {
                var item=items.get(pos);
                assert section.sectionName().equals(item.itemInfo.sectionName);
                assert ordinary.stream().filter(a->a.itemInfo!=null &&
                    a.itemInfo.sectionName.equals(section.sectionName())).findFirst().get()==item;
            }
        }
        assert sections.get(0).position()==0 && seen.contains("A") && seen.contains("Z");
        items.removeAll(Arrays.asList(pins));
        assert items.equals(ordinary);
    }

    public static void main(String[] args) {
        PersonalDrawerOrder.arrange(List.of(),5,List.of());
        for (int mask=0;mask<256;mask++)
            for (int columns:new int[]{0,1,3,4,5,6,7,8})
                for (int others:new int[]{0,1,12,18,19,20,29,57}) drawer(mask,columns,others);
        for (int size=1;size<=8;size++) {
            var tiny=new ArrayList<AdapterItem>();
            for(int i=0;i<size;i++) tiny.add(app(ids[i],"A",0));
            var expected=List.copyOf(tiny);
            Collections.reverse(tiny);
            PersonalDrawerOrder.arrange(tiny,5,new ArrayList<>());
            assert tiny.equals(expected);
        }
        var grid = new CompactFolderGrid(65,8,9,3,3,390,720);
        assert grid.cellSize==83 && grid.iconSize==65;
        assert grid.padding+3*grid.cellSize+grid.bottomPadding(false)+grid.footerHeight(false)==265;
        assert grid.padding+2*grid.cellSize+grid.bottomPadding(false)+grid.footerHeight(false)==182;
        assert grid.padding+3*grid.cellSize+grid.bottomPadding(true)+grid.footerHeight(true)==282;
        for (int width:new int[]{280,386,670}) for(int height:new int[]{245,390,720})
            for (int n=2;n<=5;n++) for(int m=2;m<=5;m++) {
                grid = new CompactFolderGrid(83,8,9,n,m,width,height);
                assert grid.cellSize>=grid.iconSize && grid.iconSize>0;
                assert 2*grid.padding+n*grid.cellSize<=width;
                for(boolean multi:new boolean[]{false,true}) {
                    assert grid.padding+grid.bottomPadding(multi)+m*grid.cellSize+
                        grid.footerHeight(multi)<=height;
                    assert (grid.footerHeight(multi)>0)==multi;
                }
            }
        System.out.println("PASS: 16,384 pin/filter/column/section cases, sparse lists, equal pitch + paged folders");
    }
}
'''

with tempfile.TemporaryDirectory(prefix="pixel-layout-") as tmp:
    dest = Path(tmp)
    for symbol, body in FIXTURES.items():
        package, name = symbol.rsplit(".", 1)
        (dest / f"{name}.java").write_text(f"package {package};\npublic {body}\n")
    (dest / "LayoutTests.java").write_text(CASE)
    subprocess.run(["javac", "-d", tmp, *dest.glob("*.java"),
                    SRC / "allapps/PersonalDrawerOrder.java", SRC / "folder/CompactFolderGrid.java"],
                   check=True)
    subprocess.run(["java", "-ea", "-cp", tmp, "com.android.launcher3.allapps.LayoutTests"], check=True)
