package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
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

class EmployerPageTest {

    private static final String PAGE_URL = "https://careers.example.com/jobs/42";
    private static final String REQUEST = "jobs.ch vacancy 42";
    private static final String PAGE = "<html><body><h1>Java Engineer</h1><p>Join us.</p></body></html>";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(builder).build();
    private final EmployerPage page = new EmployerPage(builder);

    @Test
    void text_htmlPage_returnsPlainText() {
        server.expect(requestTo(PAGE_URL)).andRespond(withSuccess(PAGE, MediaType.TEXT_HTML));

        String text = page.text(PAGE_URL, REQUEST);

        assertThat(text).isEqualTo("Java Engineer\nJoin us.");
    }

    @Test
    void text_request_asksHtmlAsABrowser() {
        server.expect(requestTo(PAGE_URL))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE))
                .andExpect(header(HttpHeaders.USER_AGENT, BrowserUserAgent.VALUE))
                .andRespond(withSuccess(PAGE, MediaType.TEXT_HTML));

        page.text(PAGE_URL, REQUEST);

        server.verify();
    }

    @Test
    void text_relativeRedirect_followsIt() {
        server.expect(requestTo(PAGE_URL))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create("/en/jobs/42")));
        server.expect(requestTo("https://careers.example.com/en/jobs/42"))
                .andRespond(withSuccess(PAGE, MediaType.TEXT_HTML));

        String text = page.text(PAGE_URL, REQUEST);

        assertThat(text).isEqualTo("Java Engineer\nJoin us.");
    }

    @Test
    void text_fourthRedirect_throwsSourceException() {
        server.expect(times(4), requestTo(PAGE_URL))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create(PAGE_URL)));

        assertThatThrownBy(() -> page.text(PAGE_URL, REQUEST))
                .isExactlyInstanceOf(SourceException.class)
                .hasMessageContaining("redirects too often");
    }

    @ParameterizedTest
    @EnumSource(
            value = HttpStatus.class,
            names = {"TOO_MANY_REQUESTS", "FORBIDDEN", "NOT_FOUND", "BAD_GATEWAY"})
    void text_errorStatus_throwsSourceExceptionOnly(HttpStatus status) {
        server.expect(requestTo(PAGE_URL)).andRespond(withStatus(status));

        assertThatThrownBy(() -> page.text(PAGE_URL, REQUEST))
                .isExactlyInstanceOf(SourceException.class)
                .hasMessageContaining(REQUEST + ": employer page " + PAGE_URL + " answered HTTP " + status.value());
    }

    @Test
    void text_timeout_throwsSourceExceptionOnly() {
        server.expect(requestTo(PAGE_URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> page.text(PAGE_URL, REQUEST)).isExactlyInstanceOf(SourceException.class);
    }

    @Test
    void text_notHtml_throwsSourceException() {
        server.expect(requestTo(PAGE_URL)).andRespond(withSuccess("%PDF-1.7", MediaType.APPLICATION_PDF));

        assertThatThrownBy(() -> page.text(PAGE_URL, REQUEST))
                .isExactlyInstanceOf(SourceException.class)
                .hasMessageContaining("is not HTML");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mailto:jobs@example.com", "file:///etc/passwd", "/jobs/42", "not an address"})
    void text_notAWebAddress_throwsSourceExceptionWithoutRequest(String url) {
        assertThatThrownBy(() -> page.text(url, REQUEST))
                .isExactlyInstanceOf(SourceException.class)
                .hasMessageContaining("employer page");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://localhost:27731/",
                "http://db.localhost/",
                "http://printer.local/status",
                "http://vault.internal/",
                "http://127.0.0.1:8080/api/config",
                "http://10.0.0.1/",
                "https://172.16.0.1/",
                "http://192.168.1.1/admin",
                "http://169.254.169.254/latest",
                "http://0.0.0.0/",
                "http://[::1]:8080/"
            })
    void text_localAddress_throwsSourceExceptionWithoutRequest(String url) {
        assertThatThrownBy(() -> page.text(url, REQUEST))
                .isExactlyInstanceOf(SourceException.class)
                .hasMessage(REQUEST + ": employer page '" + url + "' points into this machine or its network");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8080/", "http://192.168.1.1/admin", "//127.0.0.1/", "http://[::1]/"})
    void text_redirectToALocalAddress_throwsSourceExceptionWithoutASecondRequest(String location) {
        server.expect(requestTo(PAGE_URL))
                .andRespond(withStatus(HttpStatus.FOUND).location(URI.create(location)));

        assertThatThrownBy(() -> page.text(PAGE_URL, REQUEST))
                .isExactlyInstanceOf(SourceException.class)
                .hasMessageContaining("points into this machine or its network");
        server.verify();
    }
}
