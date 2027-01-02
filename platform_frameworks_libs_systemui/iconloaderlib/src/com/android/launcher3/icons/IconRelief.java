package com.android.launcher3.icons;

import java.util.Arrays;

/**
 * Composes lighting into the launcher cache bitmap, before the One UI clip and user badges.
 * One workspace per BaseIconFactory, never shared across threads or retained by a view.
 */
public final class IconRelief {
    public static final String PREF = "pref_iconRelief";
    public static final int FLAT = 0;
    public static final int LIGHT = 1;
    public static final int FLOATING = 2;

    private final int n;
    final int[] pixels;
    final int[] mask;
    private final int[] blur;
    private final int[] scratch;
    private final int[] palette = new int[14];

    IconRelief(int size) {
        n = size;
        pixels = new int[n * n];
        mask = new int[n * n];
        blur = new int[n * n];
        scratch = new int[n * n];
    }

    public static int normalize(int style) {
        return style == FLAT || style == FLOATING ? style : LIGHT;
    }

    public static String suffix(int style) {
        return "|relief3:" + normalize(style);
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs((a & 255) - (b & 255)),
                Math.max(Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)),
                         Math.abs(((a >> 16) & 255) - ((b >> 16) & 255))));
    }

    private static int clamp(int value) {
        return Math.min(255, Math.max(0, value));
    }

    // An opaque foreground often contains both plate and logo. Sample all four edges to handle
    // gradients and multicolour plates. Reject noisy photographs instead of embossing their texture.
    private boolean recoverMask() {
        int colors = 0;
        int inset = Math.max(1, n / 40);
        int end = n - 1 - inset;
        for (int k = 0; k < 4; k++) {
            for (int p = inset; p <= end; p += Math.max(1, n / 32)) {
                int edge = (k & 1) == 0 ? inset : end;
                int sample = pixels[k < 2 ? edge * n + p : p * n + edge];
                int j = 0;
                while (j < colors && distance(palette[j], sample) > 25) j++;
                if (j < colors) continue;
                if (colors == palette.length) return false;
                palette[colors++] = sample;
            }
        }

        int coverage = 0;
        for (int p = 0; p < pixels.length; p++) {
            int delta = 255;
            for (int j = 0; j < colors && delta > 30; j++) {
                delta = Math.min(delta, distance(pixels[p], palette[j]));
            }
            mask[p] = clamp((delta - 30) * 6);
            coverage += mask[p];
        }
        // Resampling can leave nearly 2% stray coverage when the palette includes the logo.
        if (coverage > 5 * mask.length && coverage < 181 * mask.length) return true;
        if (coverage > 181 * mask.length) return false;

        // A white mark can extend all the way to the edge (e.g. Steam). Only use this
        // fallback for a small, well separated highlight on a predominantly coloured plate.
        int dark = 0;
        coverage = 0;
        for (int p = 0; p < pixels.length; p++) {
            int rgb = pixels[p];
            int low = Math.min(rgb & 255, Math.min((rgb >> 8) & 255, (rgb >> 16) & 255));
            if (low < 135) dark++;
            mask[p] = clamp((low - 192) * 5);
            coverage += mask[p];
        }
        return dark > mask.length / 2 && coverage > 6 * mask.length && coverage < 100 * mask.length;
    }

    // Separable sliding box sums. Two passes approximate a soft penumbra in linear time.
    private void box(int[] src, int[] dst, int radius, int step) {
        int span = 2 * radius + 1;
        for (int j = 0; j < n; j++) {
            int p = step == 1 ? j * n : j;
            int sum = 0;
            for (int i = 0; i < radius; i++) sum += src[p + i * step];
            for (int i = 0; i < n; i++, p += step) {
                if (i + radius < n) sum += src[p + radius * step];
                if (i > radius) sum -= src[p - (radius + 1) * step];
                dst[p] = (sum + radius) / span;
            }
        }
    }

    // mask initially contains the rendered foreground ARGB. pixels holds the original composite.
    void render(int style, int endPercent) {
        if (style == FLAT || n < 12) return;
        boolean high = normalize(style) == FLOATING;
        int limit = n * (n * endPercent / 100);
        boolean separate = false;
        if (limit < mask.length) {
            // An illustrated base must not cast a second shadow. For a bounded white glyph
            // use its neutral coverage, keeping punched-out details such as eyes transparent.
            for (int p = 0; p < limit; p++) {
                int c = pixels[p];
                int neutral = Math.min((c >> 16) & 255, Math.min((c >> 8) & 255, c & 255));
                mask[p] = clamp((neutral - 110) * 2);
            }
            Arrays.fill(mask, limit, mask.length, 0);
        } else {
            int weight = 0;
            for (int p = 0; p < mask.length; p++) {
                mask[p] >>>= 24;
                weight += mask[p];
            }
            separate = weight > 2 * mask.length && weight < 191 * mask.length;
            if (!separate && !recoverMask()) Arrays.fill(mask, 0);
        }

        // A dense light tile (e.g. a video screen) casts one shadow, including its printed
        // centre. Preserve punched-out details on line art and the real adaptive alpha channel.
        int samples = 0, darkInk = 0, whiteInk = 0, surface = 0, luminance = 0;
        int left = n, right = 0, topY = n, bottom = 0;
        for (int y = 0; y < n; y += 2) {
            for (int x = 0; x < n; x += 2) {
                int pos = y * n + x;
                int c = pixels[pos];
                if (mask[pos] < 128) {
                    surface++;
                    luminance += (54 * ((c >> 16) & 255) + 183 * ((c >> 8) & 255)
                            + 19 * (c & 255)) >> 8;
                    continue;
                }
                int lightness = (c & 255) + ((c >> 8) & 255) + ((c >> 16) & 255);
                if (lightness < 150) darkInk++;
                if (lightness > 702) whiteInk++;
                samples++;
                left = Math.min(left, x);
                topY = Math.min(topY, y);
                bottom = y;
                right = Math.max(right, x);
            }
        }
        if (samples == 0) {
            Arrays.fill(blur, 0);
        } else {
            if (limit == mask.length && !separate && whiteInk * 4 > (right - left + 2) * (bottom - topY + 2) * .78f) {
                for (int row = topY; row <= bottom; row++) {
                    int lo = row * n, hi = lo + n - 1;
                    while (lo < hi && mask[lo] < 224) lo++;
                    while (lo < hi && mask[hi] < 224) hi--;
                    if (lo < hi) Arrays.fill(mask, lo, hi + 1, 255);
                }
            }
            soften(high);
        }
        boolean dark = darkInk * 2 > samples;
        // A shadow alone disappears on navy and near-black backgrounds. Keep bright plates
        // subtle, raise contrast progressively on dark plates and add a narrow reflected rim.
        int plateLuma = surface == 0 ? 144 : luminance / surface;
        int boost = Math.max(0, 144 - plateLuma);
        int bright = high ? 0 : Math.max(0, plateLuma - 185);
        int castWeight = dark ? (high ? 72 : 54) : (high ? 116 : 78);
        castWeight += boost / 4 - bright / 5;
        int rim = boost / 4;
        // Light relief uses a soft upper-left key. Shift the cast down and to the right,
        // limiting horizontal samples to the current row. Keep the strong preset vertical.
        int dx = high ? 0 : Math.max(1, Math.round(n * .014f));
        int dy = Math.max(1, Math.round(n * (dark ? .78f : 1f) * (high ? .045f : .029f)));
        int offset = n * dy + dx;
        int edge = Math.max(1, Math.round(n / 110f));
        int bevel = n * edge;
        int gloss = high ? 99 : 56 - bright / 3;
        int floor = high ? 36 : 18 - bright / 6;
        int bevelLight = high ? 78 : 46 - bright / 5;
        int bevelShade = high ? 49 : 30 - bright / 7;
        int horizontalStep = high ? 0 : 120 * 256 / (n - 1);
        // Limit the final blur as well as its source. Downsampling a small folder icon
        // otherwise lets the offset shadow bleed onto the illustrated white base.
        int rows = limit == 0 ? n : limit / n;
        for (int y = 0, p = 0; y < rows; y++) {
            float v = y / (n - 1f);
            float falloff = 1 - v;
            float top = falloff * falloff * falloff;
            int shine = Math.round(top * top * gloss);
            int baseShade = rows != n ? 0 : Math.round(v * v * v * floor);
            for (int x = 0; x < n; x++, p++) {
                int c = pixels[p];
                int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                int ink = mask[p];
                int free = 255 - ink;
                int above = p >= bevel ? mask[p - bevel] : 0;
                int below = p + bevel < mask.length ? mask[p + bevel] : 0;
                if (!high) {
                    int leftInk = x >= edge ? mask[p - edge] : 0;
                    int rightInk = x + edge < n ? mask[p + edge] : 0;
                    above = (2 * above + leftInk) / 3;
                    below = (2 * below + rightInk) / 3;
                }
                int shadow = y >= dy && x >= dx ? blur[p - offset] : 0;
                int fromLeft = (high ? 256 : 316) - ((x * horizontalStep) >> 8);
                int light = (((shine * fromLeft) >> 8) * free
                        + Math.max(0, ink - above) * bevelLight) >> 8;
                // Reduce the specular lift on black plates, keep highlights on the glyph.
                if (ink < 40 && r + g + b < 160) light /= high ? 3 : 2;
                light += (Math.max(0, below - ink) * rim) >> 8;
                int cast = shadow * castWeight + above * (high ? 26 : 19);
                int shade = ((baseShade + (cast >> 8)) * free
                        + Math.max(0, ink - below) * bevelShade) >> 8;
                // Multiplicative shadows retain local hue; slightly cooler in the penumbra.
                int red = r + (((255 - r) * light - r * shade) >> 8);
                int green = g + (((255 - g) * light - g * shade) >> 8);
                int blue = b + (((255 - b) * light - b * (shade * 7 / 8)) >> 8);
                pixels[p] = (c & 0xff000000) | (red << 16) | (green << 8) | blue;
            }
        }
    }

    private void soften(boolean high) {
        int radius = Math.max(1, Math.round(n * (high ? .039f : .028f)));
        box(mask, scratch, radius, 1);
        box(scratch, blur, radius, n);
        box(blur, scratch, radius, 1);
        box(scratch, blur, radius, n);
    }
}
