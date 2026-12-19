package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.net.SocketTimeoutException;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpLogoDownloaderTest {

    private static final String LOGO_URL = "https://static.swissdevjobs.ch/logo-images/alpwerk-logo.jpg";
    private static final MediaType JPEG = MediaType.IMAGE_JPEG;
    private static final byte[] JPEG_XL = {(byte) 0xFF, 0x0A, 0x7F, 0x00};

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final HttpLogoDownloader downloader = new HttpLogoDownloader(builder);

    @Test
    void download_image_givesItsLogo() {
        server.expect(requestTo(LOGO_URL)).andRespond(withSuccess(LogoFiles.read("square-200.jpg"), JPEG));

        LogoPng logo = downloader.download(LOGO_URL);

        assertThat(logo.bytes()).startsWith(0x89, 'P', 'N', 'G');
    }

    @Test
    void download_request_asksAsTheImageOfAnotherSitesPageInChrome() {
        server.expect(requestTo(LOGO_URL))
                .andExpect(header(
                        HttpHeaders.USER_AGENT,
                        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                                + "(KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36"))
                .andExpect(header(
                        HttpHeaders.ACCEPT,
                        "image/jxl,image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"))
                .andExpect(header(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9,de;q=0.8"))
                .andExpect(header("sec-ch-ua-platform", "\"macOS\""))
                .andExpect(header("sec-ch-ua-mobile", "?0"))
                .andExpect(header("Sec-Fetch-Site", "cross-site"))
                .andExpect(header("Sec-Fetch-Mode", "no-cors"))
                .andExpect(header("Sec-Fetch-Dest", "image"))
                .andExpect(headerDoesNotExist("Upgrade-Insecure-Requests"))
                .andExpect(headerDoesNotExist("Sec-Fetch-User"))
                .andExpect(headerDoesNotExist(HttpHeaders.ACCEPT_ENCODING))
                .andRespond(withSuccess(LogoFiles.read("square-200.jpg"), JPEG));

        downloader.download(LOGO_URL);

        server.verify();
    }

    @Test
    void download_redirect_followsIt() {
        server.expect(requestTo("https://example.com/apple-touch-icon.png"))
                .andRespond(withStatus(HttpStatus.MOVED_PERMANENTLY).location(URI.create("/static/icon.png")));
        server.expect(requestTo("https://example.com/static/icon.png"))
                .andRespond(withSuccess(LogoFiles.read("square-256.png"), MediaType.IMAGE_PNG));

        downloader.download("https://example.com/apple-touch-icon.png");

        server.verify();
    }

    @Test
    void download_imageCalledHtmlByTheServer_takesItByItsContent() {
        server.expect(requestTo(LOGO_URL))
                .andRespond(withSuccess(LogoFiles.read("square-200.jpg"), MediaType.TEXT_HTML));

        LogoPng logo = downloader.download(LOGO_URL);

        assertThat(logo.bytes()).isNotEmpty();
    }

    @Test
    void download_jpegXl_isRefusedForGood() {
        server.expect(requestTo(LOGO_URL)).andRespond(withSuccess(JPEG_XL, MediaType.parseMediaType("image/jxl")));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOfSatisfying(
                        LogoRefusedException.class,
                        e -> assertThat(e.temporary()).isFalse())
                .hasMessageContaining("the file is a JPEG XL, which is not taken");
    }

    @Test
    void download_notFound_isRefusedWithTheStatus() {
        server.expect(requestTo(LOGO_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage(LOGO_URL + " answered HTTP 404");
    }

    @Test
    void download_timeout_isRefused() {
        server.expect(requestTo(LOGO_URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessageStartingWith(LOGO_URL + " could not be reached");
    }

    @Test
    void download_notFound_isFinal() {
        server.expect(requestTo(LOGO_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOfSatisfying(
                        LogoRefusedException.class,
                        e -> assertThat(e.temporary()).isFalse());
    }

    @ParameterizedTest
    @EnumSource(
            value = HttpStatus.class,
            names = {
                "INTERNAL_SERVER_ERROR",
                "BAD_GATEWAY",
                "SERVICE_UNAVAILABLE",
                "TOO_MANY_REQUESTS",
                "REQUEST_TIMEOUT"
            })
    void download_serverFailing_isTemporary(HttpStatus status) {
        server.expect(requestTo(LOGO_URL)).andRespond(withStatus(status));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOfSatisfying(
                        LogoRefusedException.class,
                        e -> assertThat(e.temporary()).isTrue());
    }

    @Test
    void download_timeout_isTemporary() {
        server.expect(requestTo(LOGO_URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOfSatisfying(
                        LogoRefusedException.class,
                        e -> assertThat(e.temporary()).isTrue());
    }

    @Test
    void download_notAnImage_isFinal() {
        server.expect(requestTo(LOGO_URL))
                .andRespond(withSuccess(LogoFiles.read("not-an-image.html"), MediaType.TEXT_HTML));

        assertThatThrownBy(() -> downloader.download(LOGO_URL))
                .isInstanceOfSatisfying(
                        LogoRefusedException.class,
                        e -> assertThat(e.temporary()).isFalse());
    }

    @Test
    void download_svg_isRefusedAfterTheRequest() {
        server.expect(requestTo("https://example.com/logo.svg"))
                .andRespond(withSuccess(LogoFiles.read("logo.svg"), MediaType.valueOf("image/svg+xml")));

        assertThatThrownBy(() -> downloader.download("https://example.com/logo.svg"))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessageStartingWith("the file is an SVG");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://localhost:8731/api/companies",
                "http://127.0.0.1/logo.png",
                "http://192.168.1.10/logo.png",
                "http://[::1]/logo.png",
                "http://printer.local/logo.png"
            })
    void download_addressOfThisMachineOrNetwork_isRefusedWithoutRequest(String link) {
        assertThatThrownBy(() -> downloader.download(link))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("'" + link + "' points into this machine or its network");
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///etc/passwd", "ftp://example.com/logo.png", "logo.png", "data:image/png;base64,AA"})
    void download_notAWebAddress_isRefusedWithoutRequest(String link) {
        assertThatThrownBy(() -> downloader.download(link))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("'" + link + "' is not a web address");
    }
}
