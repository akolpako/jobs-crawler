package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class CurlImpersonateRequestFactoryTlsTest extends LoopbackTransportTest {

    private static final HttpClientSettings TWO_SECONDS_EACH =
            HttpClientSettings.defaults().withTimeouts(Duration.ofSeconds(2), Duration.ofSeconds(2));
    private static final String OK_TEXT =
            "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello";

    @TempDir
    static Path keys;

    private static SelfSignedCertificate certificate;

    @BeforeAll
    static void makeCertificate() {
        certificate = SelfSignedCertificate.create(keys);
    }

    @Test
    void execute_trustedCertificate_offersH2ThenHttp11() throws IOException {
        RawLoopbackServer site = opened(RawLoopbackServer.tls(certificate.serverContext(), OK_TEXT));

        ClientHttpResponse response =
                trusting().createRequest(site.uri("https", "/"), HttpMethod.GET).execute();

        assertThat(response.getBody()).hasContent("hello");
        assertThat(site.offeredProtocols()).containsExactly(List.of("h2", "http/1.1"));
    }

    @Test
    void execute_throughConnectTunnel_takesTheSiteAnswer() throws IOException {
        RawLoopbackServer site = opened(RawLoopbackServer.tls(certificate.serverContext(), OK_TEXT));
        ConnectProxy proxy = opened(new ConnectProxy());
        ProxySelector.setDefault(new FixedProxySelector(new Proxy(Proxy.Type.HTTP, proxy.address())));

        ClientHttpResponse response =
                trusting().createRequest(site.uri("https", "/"), HttpMethod.GET).execute();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(200));
        assertThat(response.getBody()).hasContent("hello");
        assertThat(proxy.heads()).singleElement().asString().startsWith("CONNECT 127.0.0.1:" + site.port());
    }

    @Test
    void retrieve_untrustedCertificate_failsWithCode60() throws IOException {
        RawLoopbackServer site = opened(RawLoopbackServer.tls(certificate.serverContext(), OK_TEXT));
        RestClient client = RestClient.builder()
                .requestFactory(new CurlImpersonateRequestFactory(
                        new CurlImpersonateProperties(
                                CurlImpersonateBinary.path().toString(), "", null),
                        TWO_SECONDS_EACH))
                .build();

        assertThatThrownBy(() ->
                        client.get().uri(site.uri("https", "/")).retrieve().toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class)
                .hasMessageContaining("exited with 60");
    }

    private static CurlImpersonateRequestFactory trusting() {
        return new CurlImpersonateRequestFactory(
                new CurlImpersonateProperties(
                        CurlImpersonateBinary.path().toString(),
                        "",
                        certificate.caBundle().toString()),
                TWO_SECONDS_EACH);
    }
}
