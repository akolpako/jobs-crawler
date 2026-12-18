package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LogoImagesTest {

    private static final int TRANSPARENT = 0;
    private static final int OPAQUE = 255;

    @BeforeAll
    static void findTheReadersOfTheClassPath() {
        ImageIO.scanForPlugins();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "square-256.png",
                "square-256.webp",
                "square-200.jpg",
                "favicon-16-48.ico",
                "favicon-16-32.ico",
                "wide-400x100.png"
            })
    void toPng_takenFile_isAPngOf128Pixels(String file) {
        LogoPng logo = LogoImages.toPng(LogoFiles.read(file));

        assertThat(decoded(logo))
                .extracting(BufferedImage::getWidth, BufferedImage::getHeight)
                .containsExactly(128, 128);
    }

    @Test
    void toPng_square_fillsTheWholeSquare() {
        BufferedImage logo = decoded(LogoImages.toPng(LogoFiles.read("square-256.png")));

        assertThat(alpha(logo, 1, 1)).isEqualTo(OPAQUE);
    }

    @Test
    void toPng_iconWithTwoSizes_takesTheLargest() {
        BufferedImage logo = decoded(LogoImages.toPng(LogoFiles.read("favicon-16-48.ico")));

        assertThat(alpha(logo, 1, 1)).isEqualTo(OPAQUE);
    }

    @Test
    void toPng_wide_fitsItWholeBetweenTransparentStripes() {
        BufferedImage logo = decoded(LogoImages.toPng(LogoFiles.read("wide-400x100.png")));

        assertThat(new int[] {alpha(logo, 8, 64), alpha(logo, 20, 64), alpha(logo, 64, 52), alpha(logo, 64, 10)})
                .containsExactly(TRANSPARENT, OPAQUE, TRANSPARENT, TRANSPARENT);
    }

    @Test
    void toPng_tooSmall_isRefusedWithItsSize() {
        byte[] tiny = LogoFiles.read("tiny-16.png");

        assertThatThrownBy(() -> LogoImages.toPng(tiny))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("the picture is too small: 16 by 16 pixels, at least 32 on each side are needed");
    }

    @Test
    void toPng_notAnImage_isRefused() {
        byte[] page = LogoFiles.read("not-an-image.html");

        assertThatThrownBy(() -> LogoImages.toPng(page))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("the file is not an image");
    }

    @Test
    void toPng_svg_isRefused() {
        byte[] svg = LogoFiles.read("logo.svg");

        assertThatThrownBy(() -> LogoImages.toPng(svg))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("the file is an SVG, which is not taken: give a PNG, JPEG, GIF, WebP or ICO");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ff0a7f00", "0000000c4a584c200d0a870a00000014"})
    void toPng_jpegXl_isRefused(String start) {
        byte[] jpegXl = HexFormat.of().parseHex(start);

        assertThatThrownBy(() -> LogoImages.toPng(jpegXl))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("the file is a JPEG XL, which is not taken: give a PNG, JPEG, GIF, WebP or ICO");
    }

    @Test
    void toPng_largerThanAMegabyte_isRefused() {
        byte[] large = new byte[1024 * 1024 + 1];

        assertThatThrownBy(() -> LogoImages.toPng(large))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("the file is larger than 1 MB");
    }

    @Test
    void toPng_brokenImage_isRefused() {
        byte[] png = LogoFiles.read("square-256.png");
        byte[] cut = Arrays.copyOf(png, 40);

        assertThatThrownBy(() -> LogoImages.toPng(cut))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessageStartingWith("the image cannot be read");
    }

    private static int alpha(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) >>> 24;
    }

    private static BufferedImage decoded(LogoPng logo) {
        try {
            return ImageIO.read(new ByteArrayInputStream(logo.bytes()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
