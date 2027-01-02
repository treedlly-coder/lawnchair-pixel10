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
        "com.taobao.taobao", "com.jingdong.app.mall", "com.valvesoftware.android.steam.community",
        "com.nintendo.znca", "com.microsoft.xboxone.smartglass", "deepal.com.cn.app",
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
        items.add(app(ids[5], "A", 10));
        for (int i=ids.length-1; i>=0; i--) {
            if ((mask & (1<<i)) != 0) {
                pins[i] = app(ids[i], "B", 0);
                items.add(pins[i]);
            }
        }
        if (pins[1]!=null) items.add(app(ids[1],"B",0));
        if (pins[6]!=null) items.add(app(ids[6],"B",0));
        for (int i=0;i<others;i++) items.add(app("other."+i,i<22 ? "C":"D",0));
        items.add(app(ids[7]+".test","Z",0));
        items.add(app(ids[10]+".test","Z",0));
        var before = List.copyOf(items);
        var sections = new ArrayList<FastScrollSectionInfo>();
        PersonalDrawerOrder.arrange(items,columns,sections);
        assert items.size()==before.size() && new HashSet<>(items).containsAll(before);
        int end=items.size();
        for (int i=10;i>8;i--) if (pins[i]!=null) assert items.get(--end)==pins[i];
        var middle = new ArrayList<>(items.subList(0, end));
        if (pins[8]!=null) {
            int slot=columns>=3 ? Math.min(end-1,5*columns-1) : end-1;
            assert middle.remove(slot)==pins[8];
        }
        // Check from right to left so a missing earlier pin never shifts a later game.
        // A short list may run out of ordinary items before the requested column.
        if (columns>0) {
            for (int i=7;i>=5;i--) if (pins[i]!=null) {
                int pos = Math.min(columns+i-5,middle.size()-1);
                assert middle.remove(pos)==pins[i] : "wrong second row for "+ids[i];
            }
        }
        // In narrow grids displaced first-row pins resume after the game slots.
        int first=0;
        for (int i=0;i<(columns>0 ? 5 : 8);i++) {
            if (pins[i]!=null) assert middle.get(first++)==pins[i];
        }
        var ordinary = new ArrayList<>(before);
        ordinary.removeAll(Arrays.asList(pins));
        assert middle.subList(first,middle.size()).equals(ordinary);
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
        assert sections.get(0).position()==0;
        assert seen.contains("↓")==(end<items.size());
        for (var item:ordinary) {
            if (item.itemInfo!=null) assert seen.contains(item.itemInfo.sectionName);
        }
    }

    public static void main(String[] args) {
        PersonalDrawerOrder.arrange(List.of(),5,List.of());
        int cases=0;
        for (int mask=0;mask<(1<<ids.length);mask++)
            for (int columns=-1;columns<=10;columns++)
                for (int others:new int[]{0,1,12,18,19,20,29,57}) {
                    drawer(mask,columns,others);
                    cases++;
                }
        for (int size=1;size<=ids.length;size++) {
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
        System.out.println("PASS: "+cases+" pin/filter/column/section cases, sparse lists, equal pitch + paged folders");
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
