package io.github.akolpako.jobscrawler.domain.company;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CompanyLogoTest {

    private static final String LINK = "https://media.jobs.ch/images/1";
    private static final String OTHER_LINK = "https://media.jobs.ch/images/2";
    private static final Instant AT = Instant.parse("2026-11-20T08:00:00Z");
    private static final CompanyLogo STORED = new CompanyLogo.Stored(LINK, AT);
    private static final CompanyLogo REFUSED = new CompanyLogo.Refused(LINK, "the file is not an image", AT);
    private static final CompanyLogo NOT_FOUND = new CompanyLogo.NotFound(AT);
    private static final CompanyLogo FAILED_ONCE = new CompanyLogo.Refused(LINK, "answered HTTP 503", AT, true, 1);
    private static final CompanyLogo FAILED_THRICE = new CompanyLogo.Refused(LINK, "answered HTTP 503", AT, true, 3);

    static Stream<Arguments> tries() {
        return Stream.of(
                Arguments.of(CompanyLogo.NONE, LINK, true),
                Arguments.of(STORED, OTHER_LINK, false),
                Arguments.of(REFUSED, LINK, false),
                Arguments.of(REFUSED, OTHER_LINK, true),
                Arguments.of(FAILED_ONCE, LINK, true),
                Arguments.of(FAILED_THRICE, LINK, false),
                Arguments.of(NOT_FOUND, LINK, true));
    }

    @ParameterizedTest
    @MethodSource("counts")
    void after_refusal_countsTheAttemptsAtTheSameLink(CompanyLogo before, String link, int expected) {
        assertThat(CompanyLogo.Refused.after(before, link, "answered HTTP 503", true, AT)
                        .attempts())
                .isEqualTo(expected);
    }

    static Stream<Arguments> counts() {
        return Stream.of(
                Arguments.of(CompanyLogo.NONE, LINK, 1),
                Arguments.of(FAILED_ONCE, LINK, 2),
                Arguments.of(FAILED_ONCE, OTHER_LINK, 1));
    }

    @ParameterizedTest
    @MethodSource("tries")
    void worthTrying_link_onlyWithoutLogoAndNotRefusedBefore(CompanyLogo logo, String link, boolean expected) {
        assertThat(logo.worthTrying(link)).isEqualTo(expected);
    }

    static Stream<Arguments> toFind() {
        return Stream.of(
                Arguments.of(CompanyLogo.NONE, null, true),
                Arguments.of(CompanyLogo.NONE, LINK, false),
                Arguments.of(STORED, null, false),
                Arguments.of(REFUSED, null, false),
                Arguments.of(FAILED_ONCE, null, true),
                Arguments.of(FAILED_ONCE, LINK, false),
                Arguments.of(FAILED_THRICE, null, false),
                Arguments.of(NOT_FOUND, null, false));
    }

    @ParameterizedTest
    @MethodSource("toFind")
    void toFind_postingLink_onlyWithoutLogoFinalRefusalOrLinkForTheServer(
            CompanyLogo logo, String postingLink, boolean expected) {
        assertThat(logo.toFind(postingLink)).isEqualTo(expected);
    }

    @ParameterizedTest
    @MethodSource("siteRootRefusals")
    void missedAtTheSiteRoot_refusalOfASiteAlone_isRecognisedByItsReason(String link, String reason, boolean expected) {
        assertThat(new CompanyLogo.Refused(link, reason, AT).missedAtTheSiteRoot())
                .isEqualTo(expected);
    }

    static Stream<Arguments> siteRootRefusals() {
        return Stream.of(
                Arguments.of(
                        "https://www.bergquell.example",
                        "https://www.bergquell.example/apple-touch-icon.png: "
                                + "https://www.bergquell.example/apple-touch-icon.png answered HTTP 404",
                        true),
                Arguments.of(
                        "https://www.talwerk.example",
                        "https://www.talwerk.example/apple-touch-icon.png: "
                                + "https://www.talwerk.example/apple-touch-icon.png answered HTTP 403",
                        true),
                Arguments.of(
                        "https://www.seeblick.example",
                        "https://www.seeblick.example/apple-touch-icon.png: "
                                + "https://seeblick.example/apple-touch-icon.png answered HTTP 404",
                        true),
                Arguments.of(
                        "https://arvenholz.example/en/che",
                        "https://arvenholz.example/apple-touch-icon.png: "
                                + "https://arvenholz.example/apple-touch-icon.png answered HTTP 410",
                        true),
                Arguments.of(
                        "https://www.brisago.example",
                        "https://www.brisago.example/apple-touch-icon.png: "
                                + "https://www.brisago.example/cookie-check-d973?l=%2Fapple%2Dtouch%2Dicon%2Epng answered HTTP 400",
                        true),
                Arguments.of(
                        "https://www.postquelle.example",
                        "https://www.postquelle.example/apple-touch-icon.png: " + "the file is not an image",
                        true),
                Arguments.of(
                        "https://www.example.com",
                        "https://www.example.com/apple-touch-icon.png: "
                                + "the picture is too small: 16 by 16 pixels, at least 32 on each side are needed",
                        false),
                Arguments.of(
                        "https://example.com/logo.png",
                        "https://example.com/logo.png: the file is an SVG; "
                                + "https://example.com/apple-touch-icon.png: "
                                + "https://example.com/apple-touch-icon.png answered HTTP 404",
                        false),
                Arguments.of(
                        "https://example.com",
                        "https://example.com: the page declares no apple-touch-icon and "
                                + "no icon of 32 pixels or more; https://example.com/apple-touch-icon.png: "
                                + "https://example.com/apple-touch-icon.png answered HTTP 404",
                        false),
                Arguments.of(
                        "https://www.weitblick.example",
                        "https://www.weitblick.example/apple-touch-icon.png: "
                                + "https://www.weitblick.example/apple-touch-icon.png answered HTTP 500",
                        false),
                Arguments.of(
                        "https://www.morgenhorn.example",
                        "https://www.morgenhorn.example/apple-touch-icon.png: "
                                + "https://www.morgenhorn.example/apple-touch-icon.png could not be reached: I/O error",
                        false),
                Arguments.of(
                        "https://example.com/apple-touch-icon.png",
                        "https://example.com/apple-touch-icon.png: "
                                + "https://example.com/apple-touch-icon.png answered HTTP 404",
                        false),
                Arguments.of(
                        "https://other.com",
                        "https://example.com/apple-touch-icon.png: "
                                + "https://example.com/apple-touch-icon.png answered HTTP 404",
                        false));
    }

    @ParameterizedTest
    @MethodSource("faviconMissed")
    void missedTheFavicon_pageReadWithoutIcon_onlyWhileTheFaviconWasNotTried(
            String reason, boolean temporary, boolean expected) {
        assertThat(new CompanyLogo.Refused("https://example.com", reason, AT, temporary, 1).missedTheFavicon())
                .isEqualTo(expected);
    }

    static Stream<Arguments> faviconMissed() {
        String noIcon = "https://example.com: the page declares no apple-touch-icon and no icon of 32 pixels or more";
        String touchIcon = "https://example.com/apple-touch-icon.png: "
                + "https://example.com/apple-touch-icon.png answered HTTP 404";
        String favicon = "https://example.com/favicon.ico: https://example.com/favicon.ico answered HTTP 404";
        return Stream.of(
                Arguments.of(noIcon + "; " + touchIcon, false, true),
                Arguments.of(
                        "https://logo.example/a.png: the file is an SVG; " + noIcon + "; " + touchIcon, false, true),
                Arguments.of(noIcon + "; " + touchIcon, true, false),
                Arguments.of(noIcon + "; " + touchIcon + "; " + favicon, false, false),
                Arguments.of(
                        "https://example.com: the page declares no apple-touch-icon and no icon the server takes; "
                                + touchIcon + "; " + favicon,
                        false,
                        false),
                Arguments.of(touchIcon, false, false),
                Arguments.of("https://example.com: https://example.com answered HTTP 403; " + touchIcon, false, false));
    }

    @ParameterizedTest
    @MethodSource("siteTurnedAway")
    void turnedAwayBySite_finalRefusal_onlyWhenTheSiteItselfAnswered400Or401Or403(
            String link, String reason, boolean expected) {
        assertThat(new CompanyLogo.Refused(link, reason, AT).turnedAwayBySite()).isEqualTo(expected);
    }

    static Stream<Arguments> siteTurnedAway() {
        return Stream.of(
                Arguments.of(
                        "https://www.felsbank.example/",
                        "https://www.felsbank.example/: https://www.felsbank.example/ answered HTTP 403; "
                                + "https://www.felsbank.example/apple-touch-icon.png: "
                                + "https://www.felsbank.example/apple-touch-icon.png answered HTTP 403",
                        true),
                Arguments.of(
                        "https://www.giessen.example",
                        "https://www.giessen.example: https://www.giessen.example/cookie-check-d973?l=%2F&v=1 "
                                + "answered HTTP 400; https://www.giessen.example/apple-touch-icon.png: "
                                + "https://www.giessen.example/apple-touch-icon.png answered HTTP 404",
                        true),
                Arguments.of(
                        "https://www.zinne.example",
                        "https://www.zinne.example: https://zinne.example/ answered HTTP 401; "
                                + "https://www.zinne.example/apple-touch-icon.png: "
                                + "https://www.zinne.example/apple-touch-icon.png answered HTTP 404",
                        true),
                Arguments.of(
                        "https://img.logoservice.example/felsbank.example",
                        "https://img.logoservice.example/felsbank.example: "
                                + "https://img.logoservice.example/felsbank.example answered HTTP 401; "
                                + "https://felsbank.example: the page declares no apple-touch-icon and no icon of "
                                + "32 pixels or more; https://felsbank.example/apple-touch-icon.png: "
                                + "https://felsbank.example/apple-touch-icon.png answered HTTP 404",
                        false),
                Arguments.of(
                        "https://www.felsbank.example",
                        "https://www.felsbank.example: https://login.othersite.example/ answered HTTP 403; "
                                + "https://www.felsbank.example/apple-touch-icon.png: "
                                + "https://www.felsbank.example/apple-touch-icon.png answered HTTP 404",
                        false),
                Arguments.of(
                        "https://www.felsbank.example",
                        "https://www.felsbank.example/icon.png (declared by https://www.felsbank.example): "
                                + "https://www.felsbank.example/icon.png answered HTTP 403; "
                                + "https://www.felsbank.example/apple-touch-icon.png: the file is not an image",
                        false),
                Arguments.of(
                        "https://www.felsbank.example",
                        "https://www.felsbank.example: https://www.felsbank.example/ answered HTTP 404; "
                                + "https://www.felsbank.example/apple-touch-icon.png: "
                                + "https://www.felsbank.example/apple-touch-icon.png answered HTTP 404",
                        false),
                Arguments.of(
                        "https://example.com/apple-touch-icon.png",
                        "https://example.com/apple-touch-icon.png: "
                                + "https://example.com/apple-touch-icon.png answered HTTP 403",
                        false),
                Arguments.of(
                        "https://example.com/logo.png", "https://example.com/logo.png: the file is an SVG", false));
    }

    @Test
    void turnedAwayBySite_temporaryRefusal_isNot() {
        CompanyLogo.Refused refused = new CompanyLogo.Refused(
                "https://www.felsbank.example",
                "https://www.felsbank.example/apple-touch-icon.png: "
                        + "https://www.felsbank.example/apple-touch-icon.png answered HTTP 403",
                AT,
                true,
                1);

        assertThat(refused.turnedAwayBySite()).isFalse();
    }
}
