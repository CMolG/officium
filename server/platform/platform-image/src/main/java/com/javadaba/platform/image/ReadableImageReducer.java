package com.javadaba.platform.image;

import java.awt.image.BufferedImage;

/**
 * The lightest image an AI can still read (JAVA-3090). A vision model works at about 1568 px on the
 * long side and about 1.15 megapixels, and scales anything larger down before it looks. So pixels
 * past that cost bytes and add nothing: this reducer fits the image into that box first, never
 * upscaling. A tall or wide image (a full-page screenshot) is the exception: its short side never drops below
 * {@value #MIN_SHORT_SIDE} px, or its text would be unreadable to a person and to a model that crops it. Then it
 * keeps the structure a model reads, at the fewest bytes:
 *
 * <ul>
 * <li>A graphic (a screenshot, a UI, a diagram: flat colors and hard edges) stays PNG, so text and
 * edges are never smeared. The smallest of truecolor and palettes of 256, 128 and 64 colors whose
 * luma SSIM against the fitted image is at least {@value #GRAPHIC_FLOOR} wins.
 * <li>A photo becomes the lowest-quality JPEG whose SSIM is at least {@value #PHOTO_FLOOR}.
 * </ul>
 *
 * <p>The SSIM reference is the fitted image: shrinking to the model's size is the point, not a loss to
 * measure. Nothing is ever stored larger than its cleaned original, which keeps no EXIF, GPS or XMP: a
 * resampled page can lose the palette its original had, and then the original wins.
 */
public final class ReadableImageReducer {

    /** The long side a vision model reads at. */
    public static final int MAX_LONG_SIDE = 1568;
    /** The area a vision model reads at. */
    public static final long MAX_AREA = 1_150_000L;
    /** The narrowest a page's text stays readable at: a full-page screenshot keeps at least this width. */
    public static final int MIN_SHORT_SIDE = 768;
    public static final double GRAPHIC_FLOOR = 0.97;
    public static final double PHOTO_FLOOR = 0.95;

    /** Shaving under a tenth off resamples every edge for no saving: the image keeps its size. */
    private static final double KEEP_SIZE_ABOVE = 0.9;
    private static final int[] PALETTES = {256, 128, 64};
    /** Share of pixels equal to their right neighbour: a UI is mostly flat, a photo almost never. */
    private static final double GRAPHIC_FLATNESS = 0.5;
    private static final float JPEG_LOW = 0.30f;
    private static final float JPEG_HIGH = 0.95f;
    private static final int JPEG_STEPS = 7;

    private record Candidate(byte[] bytes, ImageFormat format, double ssim, double quality) {
    }

    private final ImageLimits limits;
    private final ImageCleaner cleaner;

    public ReadableImageReducer(ImageLimits limits) {
        this.limits = limits;
        this.cleaner = new ImageCleaner(limits);
    }

    public ReducedImage reduce(byte[] original) {
        ImageInfo info = ImageProbe.probe(original, limits);
        BufferedImage upright = cleaner.decodeUpright(original);
        BufferedImage fitted = Pixels.toArgb(fit(upright));
        Candidate best = isGraphic(fitted) ? graphic(fitted) : photo(fitted);
        byte[] cleaned = cleaner.cleanOriginal(original);
        if (cleaned.length <= best.bytes().length) {
            return new ReducedImage(cleaned, info.format(), info.width(), info.height(), 1.0, Double.NaN,
                    ReducedImage.Kind.CLEANED_ORIGINAL);
        }
        return new ReducedImage(best.bytes(), best.format(), fitted.getWidth(), fitted.getHeight(), best.ssim(),
                best.quality(), ReducedImage.Kind.REENCODED);
    }

    /** The size this reducer stores {@code width} x {@code height} at: inside the model's box unless that would
     *  make the short side unreadable, and never larger. */
    public static int[] fittedSize(int width, int height) {
        double box = Math.min(1.0, Math.min((double) MAX_LONG_SIDE / Math.max(width, height),
                Math.sqrt((double) MAX_AREA / ((double) width * height))));
        double scale = Math.max(box, Math.min(1.0, (double) MIN_SHORT_SIDE / Math.min(width, height)));
        if (scale >= KEEP_SIZE_ABOVE) {
            return new int[]{width, height};
        }
        return new int[]{Math.max(1, (int) Math.floor(width * scale)), Math.max(1, (int) Math.floor(height * scale))};
    }

    private static BufferedImage fit(BufferedImage image) {
        int[] size = fittedSize(image.getWidth(), image.getHeight());
        return Thumbnailer.fit(image, size[0], size[1]);
    }

    static boolean isGraphic(BufferedImage argb) {
        if (Pixels.hasAlpha(argb)) {
            return true; // JPEG has no alpha: a transparent image stays PNG.
        }
        int w = argb.getWidth();
        int[] px = Pixels.data(argb);
        long same = 0;
        long pairs = 0;
        for (int i = 0; i + 1 < px.length; i++) {
            if ((i + 1) % w == 0) {
                continue;
            }
            pairs++;
            if (px[i] == px[i + 1]) {
                same++;
            }
        }
        return pairs == 0 || (double) same / pairs >= GRAPHIC_FLATNESS;
    }

    private static Candidate graphic(BufferedImage argb) {
        Ssim reference = Ssim.of(argb);
        Candidate best = new Candidate(Codecs.png(argb), ImageFormat.PNG, 1.0, 1.0);
        boolean alpha = Pixels.hasAlpha(argb);
        for (int colors : PALETTES) {
            byte[] quantized = Codecs.writePng(WuQuantizer.quantize(argb, colors, alpha));
            if (quantized.length >= best.bytes().length) {
                continue;
            }
            double score = reference.score(Pixels.toArgb(Pixels.decode(quantized)));
            if (score < GRAPHIC_FLOOR) {
                break; // Fewer colors only lose more.
            }
            best = new Candidate(quantized, ImageFormat.PNG, score, 0);
        }
        return best;
    }

    private static Candidate photo(BufferedImage argb) {
        BufferedImage rgb = Pixels.toArgb(Pixels.rgbOverWhite(argb));
        Ssim reference = Ssim.of(rgb);
        float lo = JPEG_LOW;
        float hi = JPEG_HIGH;
        Candidate best = null;
        for (int i = 0; i < JPEG_STEPS; i++) {
            float mid = (lo + hi) / 2;
            byte[] bytes = Codecs.jpeg(rgb, mid);
            double score = reference.score(Pixels.toArgb(Pixels.decode(bytes)));
            if (score >= PHOTO_FLOOR) {
                best = new Candidate(bytes, ImageFormat.JPEG, score, mid);
                hi = mid;
            } else {
                lo = mid;
            }
        }
        if (best != null) {
            return best;
        }
        byte[] bytes = Codecs.jpeg(rgb, JPEG_HIGH);
        return new Candidate(bytes, ImageFormat.JPEG, reference.score(Pixels.toArgb(Pixels.decode(bytes))), JPEG_HIGH);
    }
}
