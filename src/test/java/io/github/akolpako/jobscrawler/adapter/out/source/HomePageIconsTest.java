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
    void declared_faviconsWithoutSizesOrTooSmall_givesNone() {
        assertThat(HomePageIcons.declared(HomePageFiles.read("no-icon.html"), PAGE))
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
