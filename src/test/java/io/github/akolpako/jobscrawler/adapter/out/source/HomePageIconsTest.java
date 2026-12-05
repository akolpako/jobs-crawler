package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HomePageIconsTest {

    private static final String PAGE = "https://www.example.com/de/";

    @Test
    void declared_appleTouchIcons_givesTheLargest() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("apple-touch-icon.html"), PAGE))
                .contains("https://cdn.example.com/icons/touch-180.png");
    }

    @Test
    void declared_precomposedInUpperCase_givesIt() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("precomposed.html"), PAGE))
                .contains("https://www.example.com/touch-precomposed.png");
    }

    @Test
    void declared_iconsWithSizesOnly_givesTheLargest() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("icon-sizes.html"), PAGE))
                .contains("https://www.example.com/android-chrome-192.png");
    }

    @Test
    void declared_relativeHref_resolvesItAgainstThePage() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("relative-href.html"), PAGE))
                .contains("https://www.example.com/de/assets/img/touch-icon.png");
    }

    @Test
    void declared_relativeHrefUnderABase_resolvesItAgainstTheBase() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("base-href.html"), PAGE))
                .contains("https://static.example.com/site/touch-icon.png");
    }

    @Test
    void declared_iconsTooSmallOrNoWebAddresses_givesNone() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("no-icon.html"), PAGE))
                .isEmpty();
    }

    @Test
    void declared_iconsWithoutSizes_givesTheFirstThatIsNoSvg() {
        String html = "<head><link rel=\"icon\" href=\"/mark.svg\">"
                + "<link rel=\"icon\" type=\"image/svg+xml\" href=\"/mark\">"
                + "<link rel=\"icon\" type=\"image/png\" href=\"/favicon-48.png\">"
                + "<link rel=\"icon\" href=\"/favicon.ico\"></head>";

        assertThat(HomePageIcons.declared(html.getBytes(StandardCharsets.UTF_8), PAGE))
                .contains("https://www.example.com/favicon-48.png");
    }

    @Test
    void declared_iconWithSizesAndOneWithout_givesTheOneWithSizes() {
        String html = "<head><link rel=\"icon\" href=\"/favicon.ico\">"
                + "<link rel=\"icon\" href=\"/icon-64.png\" sizes=\"64x64\"></head>";

        assertThat(HomePageIcons.declared(html.getBytes(StandardCharsets.UTF_8), PAGE))
                .contains("https://www.example.com/icon-64.png");
    }

    @ParameterizedTest
    @ValueSource(strings = {"16x16", "any", "16x16 24x24"})
    void declared_iconsOfSmallOrAnySizesOnly_givesNone(String sizes) {
        String html = "<head><link rel=\"icon\" href=\"/icon.png\" sizes=\"" + sizes + "\"></head>";

        assertThat(HomePageIcons.declared(html.getBytes(StandardCharsets.UTF_8), PAGE))
                .isEmpty();
    }

    @Test
    void declared_svgOnly_givesNone() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("svg-only.html"), PAGE))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "<html><body><p>Just a page", "\u0000\u0001 not html at all"})
    void declared_pageWithoutHead_givesNone(String html) {
        assertThat(HomePageIcons.declared(html.getBytes(StandardCharsets.UTF_8), PAGE))
                .isEmpty();
    }
}
