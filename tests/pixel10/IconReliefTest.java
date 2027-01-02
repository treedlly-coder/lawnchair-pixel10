package com.android.launcher3.icons;

import java.io.File;
import java.util.Arrays;
import java.util.Random;

import javax.imageio.ImageIO;

/** Run the actual raster pipeline on the host, without Android framework stubs. */
public final class IconReliefTest {
    private static int[] run(IconRelief fx, int style, int[] plate, int[] foreground) {
        System.arraycopy(plate, 0, fx.pixels, 0, plate.length);
        System.arraycopy(foreground, 0, fx.mask, 0, foreground.length);
        fx.render(style);
        for (int i = 0; i < plate.length; i++) {
            assert (fx.pixels[i] >>> 24) == (plate[i] >>> 24);
        }
        return fx.pixels.clone();
    }

    public static void main(String[] args) throws Exception {
        assert IconRelief.normalize(999) == IconRelief.FLOATING;
        assert !IconRelief.suffix(0).equals(IconRelief.suffix(1));
        assert !IconRelief.suffix(1).equals(IconRelief.suffix(2));
        int n = 100;
        var fx = new IconRelief(n);
        int[] plate = new int[n * n], foreground = new int[plate.length];
        Arrays.fill(plate, 0xff169cef);
        for (int y = 24; y < 70; ++y) {
            for (int x = 20; x < 80; ++x) {
                plate[y*n+x] = foreground[y*n+x] = 0xffffffff;
            }
        }
        assert Arrays.equals(plate, run(fx, 0, plate, foreground));
        int[] light = run(fx, 1, plate, foreground);
        int[] full = run(fx, 2, plate, foreground);
        assert full[5050] == plate[5050];
        assert (full[150] & 255) > (light[150] & 255);
        assert (full[7450] & 255) < (light[7450] & 255);
        assert (full[7450] & 255) < (full[7410] & 255);
        assert Arrays.equals(full, run(fx, 2, plate, plate));
        assert Arrays.equals(full, run(fx, 2, plate, new int[n * n]));
        int[] screen = plate.clone();
        for (int y = 42; y <= 56; y++) Arrays.fill(screen, y*n+46, y*n+55, plate[0]);
        assert run(fx, 2, screen, screen)[5050] == plate[0] : "shadow inside printed glyph";
        int[] blank = new int[n * n];
        Arrays.fill(blank, 0xffffffff);
        run(fx, 2, blank, blank);
        assert Arrays.stream(fx.mask).sum() == 0;
        assert Arrays.equals(full, run(fx, 2, plate, foreground)) : "stale workspace";
        for (int size : new int[]{1, 11, 12, 35, 64, 143, 192, 512}) {
            int[] noise = new Random(size).ints(size*size).toArray();
            run(new IconRelief(size), 2, noise, noise);
        }
        var assets = new IconRelief(384);
        for (String file : args) {
            int[] art = ImageIO.read(new File(file)).getRGB(0, 0, 384, 384, null, 0, 384);
            assert Arrays.equals(run(assets, 0, art, art), art);
            int[] raised = run(assets, 2, art, art);
            assert !Arrays.equals(raised, art);
            assert !Arrays.equals(raised, run(assets, 1, art, art));
            int percent = (int) Arrays.stream(assets.mask).average().orElseThrow() * 100 / 255;
            System.out.println(new File(file).getName() + " foreground " + percent + "%");
            if (!file.endsWith("_earth.png")) {
                assert percent > 5 && percent < 55 : file;
            }
        }
        assert args.length == 18;
        System.out.println("PASS styles, alpha, light direction, workspace reuse, scale, fallback and bundled art");
    }
}
