package com.android.launcher3.icons;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.Random;

import javax.imageio.ImageIO;

/** Run the actual raster pipeline on the host, without Android framework stubs. */
public final class IconReliefTest {
    private static int[] run(IconRelief fx, int style, int[] plate, int[] foreground) {
        return run(fx, style, plate, foreground, 100);
    }

    private static int[] run(IconRelief fx, int style, int[] plate, int[] foreground, int end) {
        System.arraycopy(plate, 0, fx.pixels, 0, plate.length);
        System.arraycopy(foreground, 0, fx.mask, 0, foreground.length);
        fx.render(style, end);
        for (int i = 0; i < plate.length; i++) {
            assert (fx.pixels[i] >>> 24) == (plate[i] >>> 24);
        }
        return fx.pixels.clone();
    }

    private static void checkSteam(BufferedImage source, int size) {
        // The fractional inset rounds down at these sizes, leaving a one-pixel overscan.
        BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var canvas = scaled.createGraphics();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            canvas.drawImage(source, -1, -1, size + 2, size + 2, null);
        } finally {
            canvas.dispose();
        }
        int[] pixels = scaled.getRGB(0, 0, size, size, null, 0, size);
        var fx = new IconRelief(size);
        run(fx, IconRelief.LIGHT, pixels, pixels);
        assert fx.mask[(size * 143 / 384) * size + size * 250 / 384] == 255 : "Steam hub lost at " + size;
        assert Arrays.stream(fx.mask).sum() > pixels.length * 255 / 8 : "Steam arm lost at " + size;
    }

    public static void main(String[] args) throws Exception {
        assert IconRelief.normalize(999) == IconRelief.LIGHT;
        for (int style = 0; style <= 2; style++) assert IconRelief.normalize(style) == style;
        assert IconRelief.suffix(1).equals("|relief3:1");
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
        assert ((light[110] >> 16) & 255) > ((light[189] >> 16) & 255) : "key light direction";
        assert (light[5081] & 255) < (light[5018] & 255) : "directional cast";
        assert (full[5081] & 255) == (full[5018] & 255) : "strong preset changed";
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
        int[] porcelain = run(fx, 1, blank, blank);
        assert (porcelain[9950] & 255) >= 247 : "grey fringe on white";
        run(fx, 2, blank, blank);
        assert Arrays.stream(fx.mask).sum() == 0;
        assert Arrays.equals(full, run(fx, 2, plate, foreground)) : "stale workspace";
        for (int size : new int[]{1, 11, 12, 35, 64, 143, 192, 512}) {
            int[] noise = new Random(size).ints(size*size).toArray();
            var workspace = new IconRelief(size);
            run(workspace, 1, noise, noise);
            run(workspace, 2, noise, noise);
        }
        // The last row of the glyph sits directly above the illustrated base in a small
        // preview. Neither a bevel nor an offset blur should leak past the mask boundary.
        for (int size = 12; size <= 96; size++) {
            int split = size * (size * 72 / 100);
            int[] cover = new int[size * size];
            Arrays.fill(cover, 0xff1677ff);
            Arrays.fill(cover, split - 2 * size, cover.length, 0xffffffff);
            var preview = new IconRelief(size);
            for (int style = 1; style <= 2; style++) {
                int[] out = run(preview, style, cover, cover, 72);
                assert Arrays.equals(cover, split, cover.length, out, split, out.length);
            }
        }
        int[] navy = plate.clone();
        for (int i = 0; i < navy.length; i++) if (foreground[i] == 0) navy[i] = 0xff101520;
        int[] lit = run(fx, 1, navy, foreground);
        assert (lit[2350] & 255) > (lit[2310] & 255) : "missing reflected rim on navy";
        assert (lit[7250] & 255) < (lit[7210] & 255) : "missing shadow on navy";
        var assets = new IconRelief(384);
        for (String file : args) {
            BufferedImage source = ImageIO.read(new File(file));
            if (file.endsWith("_steam.png")) {
                checkSteam(source, 84);
                checkSteam(source, 132);
            }
            int[] art = source.getRGB(0, 0, 384, 384, null, 0, 384);
            assert Arrays.equals(run(assets, 0, art, art), art);
            boolean earth = file.endsWith("_earth.png");
            boolean book = file.endsWith("_weread.png");
            int end = earth ? 0 : book ? 72 : 100;
            int[] raised = run(assets, 2, art, art, end);
            assert !Arrays.equals(raised, art);
            int[] lightArt = run(assets, 1, art, art, end);
            assert !Arrays.equals(raised, lightArt);
            if (book) {
                assert assets.mask[218 * 384 + 288] == 255;
                assert assets.mask[193 * 384 + 272] == 0;
                for (int p = 293 * 384; p < art.length; p++) {
                    assert assets.mask[p] == 0;
                    if (art[p] == 0xffffffff) assert lightArt[p] == art[p] && raised[p] == art[p];
                }
            }
            int percent = (int) Arrays.stream(assets.mask).average().orElseThrow() * 100 / 255;
            System.out.println(new File(file).getName() + " foreground " + percent + "%");
            if (earth) {
                assert Arrays.stream(assets.mask).sum() == 0;
            } else if (book) {
                assert percent >= 4 && percent <= 6;
            } else {
                assert percent > 5 && percent < 55 : file;
            }
        }
        assert args.length == 19;
        System.out.println("PASS styles, alpha, light direction, workspace reuse, scale, fallback and bundled art");
    }
}
