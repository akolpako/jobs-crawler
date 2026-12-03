package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.application.port.out.company.HomePage;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpHomePageReaderTest {

    private static final String WEBSITE = "https://example.com";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final HttpHomePageReader reader = new HttpHomePageReader(builder);

    @Test
    void read_pageWithTouchIcon_givesItsIcon() {
        server.expect(requestTo(WEBSITE))
                .andRespond(withSuccess(HomePageFiles.read("apple-touch-icon.html"), MediaType.TEXT_HTML));

        HomePage page = reader.read(WEBSITE);

        assertThat(page).isEqualTo(new HomePage(WEBSITE, "https://cdn.example.com/icons/touch-180.png"));
    }

    @Test
    void read_request_asksAPageAsABrowser() {
        server.expect(requestTo(WEBSITE))
                .andExpect(header(HttpHeaders.USER_AGENT, BrowserUserAgent.VALUE))
                .andExpect(header(HttpHeaders.ACCEPT, "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8"))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));

        reader.read(WEBSITE);

        server.verify();
    }

    @Test
    void read_redirectedPageWithRelativeHref_resolvesItAgainstTheAnsweringPage() {
        server.expect(requestTo(WEBSITE))
                .andRespond(
                        withStatus(HttpStatus.MOVED_PERMANENTLY).location(URI.create("https://www.example.ch/de/")));
        server.expect(requestTo("https://www.example.ch/de/"))
                .andRespond(withSuccess(HomePageFiles.read("relative-href.html"), MediaType.TEXT_HTML));

        HomePage page = reader.read(WEBSITE);

        assertThat(page)
                .isEqualTo(new HomePage(
                        "https://www.example.ch/de/", "https://www.example.ch/de/assets/img/touch-icon.png"));
    }

    @Test
    void read_pageWithoutIcon_givesTheAddressWithoutIcon() {
        server.expect(requestTo(WEBSITE))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));

        HomePage page = reader.read(WEBSITE);

        assertThat(page).isEqualTo(new HomePage(WEBSITE, null));
    }

    @Test
    void read_pageLargerThanTheLimit_findsTheIconInItsBeginning() {
        byte[] head = HomePageFiles.read("apple-touch-icon.html");
        byte[] page = new byte[HttpHomePageReader.MAX_BYTES * 2];
        System.arraycopy(head, 0, page, 0, head.length);
        server.expect(requestTo(WEBSITE)).andRespond(withSuccess(page, MediaType.TEXT_HTML));

        HomePage read = reader.read(WEBSITE);

        assertThat(read.icon()).isEqualTo("https://cdn.example.com/icons/touch-180.png");
    }

    @Test
    void read_serverFailing_isRefusedForAWhile() {
        server.expect(requestTo(WEBSITE)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> reader.read(WEBSITE))
                .isInstanceOfSatisfying(
                        LogoRefusedException.class,
                        e -> assertThat(e.temporary()).isTrue())
                .hasMessage(WEBSITE + " answered HTTP 500");
    }

    @Test
    void read_redirectIntoTheLocalNetwork_isRefused() {
        server.expect(requestTo(WEBSITE))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create("http://192.168.1.1/")));

        assertThatThrownBy(() -> reader.read(WEBSITE))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage("'http://192.168.1.1/' points into this machine or its network");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8731/", "http://10.0.0.5/", "file:///etc/passwd"})
    void read_addressNotOnTheWeb_isRefusedWithoutRequest(String website) {
        assertThatThrownBy(() -> reader.read(website)).isInstanceOf(LogoRefusedException.class);
    }

    @Test
    void read_tooManyRedirects_isRefused() {
        server.expect(requestTo(WEBSITE))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create("/a")));
        server.expect(requestTo(WEBSITE + "/a"))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create("/b")));
        server.expect(requestTo(WEBSITE + "/b"))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create("/c")));
        server.expect(requestTo(WEBSITE + "/c"))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create("/d")));

        assertThatThrownBy(() -> reader.read(WEBSITE))
                .isInstanceOf(LogoRefusedException.class)
                .hasMessage(WEBSITE + "/c redirects too often");
    }

    @Test
    void read_pageInLatin1_isDecodedByItsMeta() {
        String html = "<html><head><meta charset=\"iso-8859-1\"><link rel=\"apple-touch-icon\" href=\"/bär.png\">";
        server.expect(requestTo(WEBSITE))
                .andRespond(withSuccess(html.getBytes(StandardCharsets.ISO_8859_1), MediaType.TEXT_HTML));

        HomePage page = reader.read(WEBSITE);

        assertThat(page.icon()).isEqualTo("https://example.com/bär.png");
    }
}
