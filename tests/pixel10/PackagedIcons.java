import java.awt.image.BufferedImage;
import java.io.File;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/** Compare decoded PNG pixels after aapt2/R8, including any renamed resource paths. */
class PackagedIcons {
    private static int pixel(BufferedImage image, int x, int y) {
        // aapt2 stores RGB images with identical channels as single-channel PNGs.
        // getRGB applies an extra gray-to-sRGB color transform in this case.
        if (image.getType() == BufferedImage.TYPE_BYTE_GRAY) {
            int gray = image.getRaster().getSample(x, y, 0);
            return 0xff000000 | (gray * 0x010101);
        }
        return image.getRGB(x, y);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3 || args.length % 2 != 1) throw new AssertionError("Expected APK and resource pairs");
        try (ZipFile zip = new ZipFile(args[0])) {
            for (int i = 1; i < args.length; i += 2) {
                BufferedImage src = ImageIO.read(new File(args[i]));
                BufferedImage dst;
                try (var stream = zip.getInputStream(zip.getEntry(args[i + 1]))) {
                    dst = ImageIO.read(stream);
                }
                if (src.getWidth() != 384 || src.getHeight() != 384
                        || dst.getWidth() != 384 || dst.getHeight() != 384) {
                    throw new AssertionError("Wrong size for " + args[i]);
                }
                for (int y = 0; y < 384; y++) {
                    for (int x = 0; x < 384; x++) {
                        int expected = pixel(src, x, y);
                        if (expected >>> 24 != 255 || expected != pixel(dst, x, y)) {
                            throw new AssertionError(args[i] + " differs at " + x + ", " + y);
                        }
                    }
                }
            }
        }
        int count = (args.length - 1) / 2;
        System.out.println("PASS " + count + " full-bleed icons, all " + (count * 384 * 384) + " decoded pixels match");
    }
}
