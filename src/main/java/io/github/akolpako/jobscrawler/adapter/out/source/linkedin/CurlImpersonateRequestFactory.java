package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;

/**
 * Sends each request by one curl-impersonate process, so that TLS and HTTP/2 look like the browser of the profile.
 * Over {@code https} the protocol follows ALPN as the browser's would; over plain {@code http} it is HTTP/1.1, where
 * curl would otherwise ask for an upgrade no browser asks for. The proxy comes from {@link java.net.ProxySelector},
 * since the one of the JVM does not reach a child process. Without {@code -L} and {@code --retry} one request is one
 * exchange with the site.
 */
public final class CurlImpersonateRequestFactory implements ClientHttpRequestFactory {

    private static final Duration DEFAULT_CONNECT = Duration.ofSeconds(10);
    private static final Duration DEFAULT_READ = Duration.ofSeconds(30);

    private final CurlImpersonateProperties curl;
    private final CurlCommand.Timeouts timeouts;

    /** {@code --connect-timeout} is the connect timeout; {@code --max-time} is connect plus read. */
    public CurlImpersonateRequestFactory(CurlImpersonateProperties curl, HttpClientSettings settings) {
        this.curl = curl;
        Duration connect = settings.connectTimeout();
        Duration read = settings.readTimeout();
        Duration connectTimeout = connect == null ? DEFAULT_CONNECT : connect;
        this.timeouts =
                new CurlCommand.Timeouts(connectTimeout, connectTimeout.plus(read == null ? DEFAULT_READ : read));
    }

    /** @throws IllegalArgumentException on a method other than GET */
    @Override
    public ClientHttpRequest createRequest(URI uri, HttpMethod httpMethod) {
        if (!HttpMethod.GET.equals(httpMethod)) {
            throw new IllegalArgumentException("curl-impersonate sends only GET, not " + httpMethod);
        }
        return new CurlImpersonateRequest(uri, curl, timeouts);
    }
}
