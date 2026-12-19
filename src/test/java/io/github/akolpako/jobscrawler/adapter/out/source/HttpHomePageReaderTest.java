package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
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

    private static final String CHROME_ON_MAC = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36";
    private static final String COOKIE_CHECK = "https://www.example.com/cookie-check-d973?l=%2F&v=1&h=2";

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
    void read_request_opensThePageAsChromeFromTheAddressBar() {
        server.expect(requestTo(WEBSITE))
                .andExpect(header(HttpHeaders.USER_AGENT, CHROME_ON_MAC))
                .andExpect(header(
                        HttpHeaders.ACCEPT,
                        "text/html,application/xhtml+xml,application/xml;q=0.9,image/jxl,image/avif,image/webp,image/apng,"
                                + "*/*;q=0.8,application/signed-exchange;v=b3;q=0.7"))
                .andExpect(header(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9,de;q=0.8"))
                .andExpect(header(
                        "sec-ch-ua", "\"Chromium\";v=\"154\", \"Google Chrome\";v=\"154\", \"Not A(Brand\";v=\"99\""))
                .andExpect(header("sec-ch-ua-mobile", "?0"))
                .andExpect(header("sec-ch-ua-platform", "\"macOS\""))
                .andExpect(header("Upgrade-Insecure-Requests", "1"))
                .andExpect(header("Sec-Fetch-Site", "none"))
                .andExpect(header("Sec-Fetch-Mode", "navigate"))
                .andExpect(header("Sec-Fetch-User", "?1"))
                .andExpect(header("Sec-Fetch-Dest", "document"))
                .andExpect(headerDoesNotExist(HttpHeaders.ACCEPT_ENCODING))
                .andExpect(headerDoesNotExist(HttpHeaders.COOKIE))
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

    @Test
    void read_cookieCheckRedirect_comesBackWithTheCookies() {
        server.expect(requestTo("https://www.example.com"))
                .andExpect(headerDoesNotExist(HttpHeaders.COOKIE))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(URI.create(COOKIE_CHECK))
                        .header(HttpHeaders.SET_COOKIE, "AL_SESS-S=abc; Path=/; Secure; HttpOnly")
                        .header(HttpHeaders.SET_COOKIE, "AL_BALANCE-S=b1; Domain=.example.com; Path=/"));
        server.expect(requestTo(COOKIE_CHECK))
                .andExpect(header(HttpHeaders.COOKIE, "AL_SESS-S=abc; AL_BALANCE-S=b1"))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(URI.create("/"))
                        .header(HttpHeaders.SET_COOKIE, "AL_SESS-S=def; Path=/"));
        server.expect(requestTo("https://www.example.com/"))
                .andExpect(header(HttpHeaders.COOKIE, "AL_SESS-S=def; AL_BALANCE-S=b1"))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));

        HomePage page = reader.read("https://www.example.com");

        assertThat(page).isEqualTo(new HomePage("https://www.example.com/", null));
    }

    @Test
    void read_redirectToAnotherSite_takesNoCookieAlong() {
        server.expect(requestTo("https://www.example.com"))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(URI.create("https://www.example.org/"))
                        .header(HttpHeaders.SET_COOKIE, "session=abc; Path=/"));
        server.expect(requestTo("https://www.example.org/"))
                .andExpect(headerDoesNotExist(HttpHeaders.COOKIE))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));

        reader.read("https://www.example.com");

        server.verify();
    }

    @Test
    void read_cookieForAnotherPathOrOverHttpsOnly_isNotSent() {
        server.expect(requestTo("https://www.example.com"))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(URI.create("http://www.example.com/de/"))
                        .header(HttpHeaders.SET_COOKIE, "admin=1; Path=/admin")
                        .header(HttpHeaders.SET_COOKIE, "secret=1; Path=/; Secure")
                        .header(HttpHeaders.SET_COOKIE, "public=1; Path=/de"));
        server.expect(requestTo("http://www.example.com/de/"))
                .andExpect(header(HttpHeaders.COOKIE, "public=1"))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));

        reader.read("https://www.example.com");

        server.verify();
    }

    @Test
    void read_secondCall_sendsNoCookieOfTheFirst() {
        server.expect(requestTo("https://www.example.com"))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(URI.create("/"))
                        .header(HttpHeaders.SET_COOKIE, "session=abc; Path=/"));
        server.expect(requestTo("https://www.example.com/"))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));
        server.expect(requestTo("https://www.example.com/"))
                .andExpect(headerDoesNotExist(HttpHeaders.COOKIE))
                .andRespond(withSuccess(HomePageFiles.read("no-icon.html"), MediaType.TEXT_HTML));
        reader.read("https://www.example.com");

        reader.read("https://www.example.com/");

        server.verify();
    }
}
