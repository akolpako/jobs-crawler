package io.github.akolpako.jobscrawler.adapter.out.source;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Keeps the address and headers of every request an adapter's {@code RestClient} sends, for
 * {@link VacancySourceContract}.
 */
public final class SentRequests implements ClientHttpRequestInterceptor {

    private final List<HttpHeaders> headers = new ArrayList<>();
    private final List<URI> uris = new ArrayList<>();

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        headers.add(HttpHeaders.copyOf(request.getHeaders()));
        uris.add(request.getURI());
        return execution.execute(request, body);
    }

    /** Headers of the requests sent so far, in order. */
    public List<HttpHeaders> headers() {
        return List.copyOf(headers);
    }

    /** Addresses of the requests sent so far, in order. */
    public List<URI> uris() {
        return List.copyOf(uris);
    }
}
