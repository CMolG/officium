package com.javadaba.platform.image;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class ReadableImageReducerTest {

    private static final ImageLimits LIMITS = ImageLimits.ofBytes(50_000_000);
    private final ReadableImageReducer reducer = new ReadableImageReducer(LIMITS);

    @Test
    void aLargeUiScreenshotFitsTheModelsBoxAsASmallerPngThatKeepsItsStructure() {
        BufferedImage ui = ui(2560, 1600);
        byte[] original = Fixtures.encode(ui, "png");
        ReducedImage out = reducer.reduce(original);
        assertThat(out.format()).isEqualTo(ImageFormat.PNG);
        assertThat(out.width()).isLessThanOrEqualTo(ReadableImageReducer.MAX_LONG_SIDE);
        assertThat((long) out.width() * out.height()).isLessThanOrEqualTo(ReadableImageReducer.MAX_AREA);
        assertThat(out.width() * 1600).isCloseTo(out.height() * 2560, org.assertj.core.data.Offset.offset(2560));
        BufferedImage fitted = Pixels.toArgb(Thumbnailer.fit(ui, out.width(), out.height()));
        byte[] truecolor = Codecs.png(fitted);
        assertThat(out.bytes().length).isLessThan(truecolor.length);
        assertThat(Ssim.of(fitted).score(Pixels.toArgb(Pixels.decode(out.bytes()))))
                .isGreaterThanOrEqualTo(ReadableImageReducer.GRAPHIC_FLOOR);
    }

    @Test
    void aPhotoBecomesASmallerJpeg() {
        byte[] original = Fixtures.encode(Fixtures.photo(1200, 900, 7), "png");
        ReducedImage out = reducer.reduce(original);
        assertThat(out.format()).isEqualTo(ImageFormat.JPEG);
        assertThat(out.bytes().length).isLessThan(original.length);
        assertThat(out.ssim()).isGreaterThanOrEqualTo(ReadableImageReducer.PHOTO_FLOOR);
    }

    @Test
    void anImageInsideTheBoxKeepsItsSize() {
        ReducedImage out = reducer.reduce(Fixtures.encode(Fixtures.screenshot(400, 300), "png"));
        BufferedImage back = Pixels.decode(out.bytes());
        assertThat(back.getWidth()).isEqualTo(400);
        assertThat(back.getHeight()).isEqualTo(300);
    }

    @Test
    void aResultIsNeverLargerThanItsInput() {
        byte[] tinyJpeg = Codecs.jpeg(Pixels.toArgb(Fixtures.photo(160, 120, 3)), 0.3f);
        assertThat(reducer.reduce(tinyJpeg).bytes().length).isLessThanOrEqualTo(tinyJpeg.length);
        byte[] smallPng = Fixtures.encode(Fixtures.screenshot(64, 48), "png");
        assertThat(reducer.reduce(smallPng).bytes().length).isLessThanOrEqualTo(smallPng.length);
    }

    @Test
    void aFullPageScreenshotKeepsAReadableWidth() {
        assertThat(ReadableImageReducer.fittedSize(1200, 4000)).containsExactly(768, 2560);
        assertThat(ReadableImageReducer.fittedSize(780, 4270)).containsExactly(780, 4270);
        assertThat(ReadableImageReducer.fittedSize(2560, 1600)[0])
                .isLessThanOrEqualTo(ReadableImageReducer.MAX_LONG_SIDE);
        assertThat(ReadableImageReducer.fittedSize(1000, 1000)).containsExactly(1000, 1000);
    }

    @Test
    void transparencyKeepsTheImageAPng() {
        BufferedImage img = ui(800, 600);
        for (int y = 0; y < 40; y++)
            for (int x = 0; x < 800; x++)
                img.setRGB(x, y, 0);
        ReducedImage out = reducer.reduce(Fixtures.encode(img, "png"));
        assertThat(out.format()).isEqualTo(ImageFormat.PNG);
        assertThat(Pixels.toArgb(Pixels.decode(out.bytes())).getRGB(5, 5) >>> 24).isZero();
    }

    /** A board-like UI: a sidebar, cards with antialiased text, a gradient header. */
    private static BufferedImage ui(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(250, 249, 246));
        g.fillRect(0, 0, w, h);
        for (int x = 0; x < w; x++) {
            g.setColor(new Color(40 + x * 60 / w, 70, 140));
            g.drawLine(x, 0, x, 60);
        }
        g.setColor(new Color(236, 233, 226));
        g.fillRect(0, 60, w / 6, h - 60);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 4; col++) {
                int x = w / 6 + 40 + col * (w * 5 / 6 - 80) / 4;
                int y = 100 + row * (h - 140) / 6;
                g.setColor(Color.WHITE);
                g.fillRoundRect(x, y, (w * 5 / 6 - 120) / 4, (h - 200) / 6, 16, 16);
                g.setColor(new Color(40, 40, 40));
                g.drawString("Card " + (row * 4 + col) + ": review the board", x + 16, y + 40);
                g.setColor(new Color(110, 110, 110));
                g.drawString("Due Friday, two checks left", x + 16, y + 72);
            }
        }
        g.dispose();
        return img;
    }
}
