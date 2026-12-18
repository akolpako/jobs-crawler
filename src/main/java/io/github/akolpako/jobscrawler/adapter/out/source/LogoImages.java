package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Turns the bytes of a downloaded logo into a {@link LogoPng}: the picture fitted whole into the square, centred on
 * a transparent ground, never cut. Whether the bytes are an image is told by their content, not by what the server
 * that sent them called them. An icon file with several sizes gives its largest.
 */
final class LogoImages {

    /** Larger files are refused before they are read. */
    static final int MAX_BYTES = 1024 * 1024;
    /** A picture whose shorter side is under this is too blurred once scaled up. */
    static final int MIN_SIDE = 32;
    /** A picture with more pixels than this is refused before it is decoded: a small file may claim a huge one. */
    private static final long MAX_PIXELS = 25_000_000L;

    private static final int SNIFFED = 512;
    /** The two ways a JPEG XL file starts: a bare codestream, and the box of a container. */
    private static final byte[] JPEG_XL_CODESTREAM = {(byte) 0xFF, 0x0A};

    private static final byte[] JPEG_XL_CONTAINER = {
        0x00, 0x00, 0x00, 0x0C, 'J', 'X', 'L', ' ', 0x0D, 0x0A, (byte) 0x87, 0x0A
    };
    private static final String BOM = "\uFEFF";

    private LogoImages() {}

    /**
     * @throws LogoRefusedException when the bytes are too many, an SVG, a JPEG XL, no image at all or a picture too small
     */
    static LogoPng toPng(byte[] bytes) {
        if (bytes.length > MAX_BYTES) {
            throw new LogoRefusedException("the file is larger than 1 MB");
        }
        if (isSvg(bytes)) {
            throw new LogoRefusedException(
                    "the file is an SVG, which is not taken: give a PNG, JPEG, GIF, WebP or ICO");
        }
        if (isJpegXl(bytes)) {
            throw new LogoRefusedException(
                    "the file is a JPEG XL, which is not taken: give a PNG, JPEG, GIF, WebP or ICO");
        }
        BufferedImage picture = largestPicture(bytes);
        int width = picture.getWidth();
        int height = picture.getHeight();
        if (Math.min(width, height) < MIN_SIDE) {
            throw new LogoRefusedException(String.format(
                    Locale.ROOT,
                    "the picture is too small: %d by %d pixels, at least %d on each side are needed",
                    width,
                    height,
                    MIN_SIDE));
        }
        return write(fitted(picture));
    }

    private static boolean isSvg(byte[] bytes) {
        String head = new String(bytes, 0, Math.min(bytes.length, SNIFFED), StandardCharsets.UTF_8)
                .stripLeading()
                .toLowerCase(Locale.ROOT);
        if (head.startsWith(BOM)) {
            head = head.substring(1).stripLeading();
        }
        boolean markup = head.startsWith("<?xml") || head.startsWith("<!doctype svg");
        return head.startsWith("<svg") || (markup && head.contains("<svg"));
    }

    private static boolean isJpegXl(byte[] bytes) {
        return startsWith(bytes, JPEG_XL_CODESTREAM) || startsWith(bytes, JPEG_XL_CONTAINER);
    }

    private static boolean startsWith(byte[] bytes, byte[] signature) {
        return bytes.length >= signature.length
                && Arrays.equals(bytes, 0, signature.length, signature, 0, signature.length);
    }

    private static BufferedImage largestPicture(byte[] bytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
            if (readers == null || !readers.hasNext()) {
                throw new LogoRefusedException("the file is not an image");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, false, true);
                return reader.read(largestIndex(reader));
            } finally {
                reader.dispose();
            }
        } catch (LogoRefusedException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new LogoRefusedException("the image cannot be read: " + e.getMessage(), e);
        }
    }

    private static int largestIndex(ImageReader reader) throws IOException {
        int count = reader.getNumImages(true);
        int largest = 0;
        long most = -1;
        for (int index = 0; index < count; index++) {
            long pixels = (long) reader.getWidth(index) * reader.getHeight(index);
            if (pixels > most) {
                most = pixels;
                largest = index;
            }
        }
        if (most > MAX_PIXELS) {
            throw new LogoRefusedException("the picture has too many pixels: " + most);
        }
        return largest;
    }

    /** The picture scaled to fit the square, halving first while it is more than twice too large. */
    private static BufferedImage fitted(BufferedImage picture) {
        double scale =
                Math.min((double) LogoPng.SIZE / picture.getWidth(), (double) LogoPng.SIZE / picture.getHeight());
        int width = Math.max(1, (int) Math.round(picture.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(picture.getHeight() * scale));
        BufferedImage current = picture;
        while (current.getWidth() / 2 >= width && current.getHeight() / 2 >= height) {
            Rectangle half = new Rectangle(0, 0, current.getWidth() / 2, current.getHeight() / 2);
            current = drawn(current, half.width, half.height, half);
        }
        Rectangle centre = new Rectangle((LogoPng.SIZE - width) / 2, (LogoPng.SIZE - height) / 2, width, height);
        return drawn(current, LogoPng.SIZE, LogoPng.SIZE, centre);
    }

    private static BufferedImage drawn(BufferedImage source, int canvasWidth, int canvasHeight, Rectangle where) {
        BufferedImage canvas = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, where.x, where.y, where.width, where.height, null);
        } finally {
            graphics.dispose();
        }
        return canvas;
    }

    private static LogoPng write(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, "png", out)) {
                throw new IllegalStateException("No PNG writer in this Java");
            }
        } catch (IOException e) {
            throw new IllegalStateException("A PNG could not be written in memory", e);
        }
        return new LogoPng(out.toByteArray());
    }
}
