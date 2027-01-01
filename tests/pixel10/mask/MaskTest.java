import android.graphics.Path;
import android.graphics.Rect;
import com.android.launcher3.icons.OneUiMask;

/** Exercise the actual iconloaderlib path against the accepted desktop preview. */
public class MaskTest {
    private static void near(float actual, float expected) {
        if (Math.abs(actual - expected) > .001f || !Float.isFinite(actual)) {
            throw new AssertionError(actual + " != " + expected);
        }
    }

    private static void checkMask(int left, int top, int width, int height) {
        Path path = OneUiMask.path(new Rect(left, top, left + width, top + height));
        assert path.commands.toString().equals("MCCCCZ");
        float[] reference = {
                .5f,0,
                .77841415f,0, 1,.07005051f, 1,.5f,
                1,.92994949f, .77841415f,1, .5f,1,
                .22158585f,1, 0,.92994949f, 0,.5f,
                0,.07005051f, .22158585f,0, .5f,0,
        };
        assert path.coords.size() == reference.length;
        for (int i = 0; i < reference.length; i += 2) {
            near(path.coords.get(i), left + width * reference[i]);
            near(path.coords.get(i + 1), top + height * reference[i + 1]);
        }
        OneUiMask.add(path, 0, 0, 40, 40);
        assert path.commands.toString().equals("MCCCCZMCCCCZ");
    }

    public static void main(String[] args) {
        checkMask(0, 0, 100, 100);
        checkMask(63, 57, 156, 156);
        checkMask(-40, 0, 220, 210);
        checkMask(0, 0, 1, 1);
        assert OneUiMask.path(new Rect(0, 0, 0, 10)).commands.isEmpty();
        for (int i = -1; i <= 101; i++) {
            Path path = new Path();
            OneUiMask.addReveal(path, 10, 30, 610, 830, 24, i / 100f);
            assert path.commands.toString().equals(i <= 0 ? "MCCCCZ" : "MCLCLCLCZ");
            for (int j = 0; j < path.coords.size(); j += 2) {
                float x = path.coords.get(j), y = path.coords.get(j + 1);
                assert x >= 10 && x <= 610 && y >= 30 && y <= 830;
            }
            if (i >= 100) {
                near(path.coords.get(0), 586);
                near(path.coords.get(1), 30);
                near(path.coords.get(6), 610);
                near(path.coords.get(7), 54);
            }
        }
        System.out.println("PASS: One UI mask, 4 viewports, appended path, empty bounds, 103 reveal steps");
    }
}
