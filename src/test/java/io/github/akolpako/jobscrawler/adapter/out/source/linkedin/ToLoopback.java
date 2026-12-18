package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.IOException;
import java.net.URI;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.support.HttpRequestWrapper;

/** Sends every request of the adapter to a loopback server instead of the site, with its path and query unchanged. */
record ToLoopback(URI server) implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        URI original = request.getURI();
        String query = original.getRawQuery() == null ? "" : "?" + original.getRawQuery();
        return execution.execute(new Redirected(request, server.resolve(original.getRawPath() + query)), body);
    }

    private static final class Redirected extends HttpRequestWrapper {

        private final URI uri;

        Redirected(HttpRequest request, URI uri) {
            super(request);
            this.uri = uri;
        }

        @Override
        public URI getURI() {
            return uri;
        }
    }
}
