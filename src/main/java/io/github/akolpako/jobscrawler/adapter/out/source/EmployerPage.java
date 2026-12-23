package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * The posting on the employer's own site, for a source whose text is empty or only points there. The employer's host
 * is not the source's: whatever goes wrong there, a refusal or an outage included, is a text not received
 * ({@link SourceException}), never a block of the source or a reason to repeat the source's request. The address
 * comes from a posting, so none that {@link LocalHosts} calls local is asked, at first or after a redirect.
 */
@Component
public class EmployerPage {

    private static final int MAX_BODY = 2 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 3;
    private static final Set<String> SCHEMES = Set.of("http", "https");

    private final RestClient client;

    public EmployerPage(RestClient.Builder builder) {
        this.client = builder.clone()
                .defaultHeader(HttpHeaders.USER_AGENT, BrowserUserAgent.VALUE)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)
                .build();
    }

    /**
     * Downloads the page, following up to three redirects, and returns its plain text.
     *
     * @param request what the source was asked, for the message of an error
     * @return the text of the page, empty when it has none
     * @throws SourceException when the address is not a web address or a local one, or the page cannot be read
     */
    public String text(String url, String request) {
        URI target = webAddress(url, request);
        for (int redirects = 0; ; redirects++) {
            Answer answer = get(target, request);
            if (!answer.status().is3xxRedirection()) {
                return answer.text(target, request);
            }
            if (redirects == MAX_REDIRECTS) {
                throw new SourceException(request + ": employer page " + target + " redirects too often");
            }
            target = webAddress(answer.redirectFrom(target, request), request);
        }
    }

    private static URI webAddress(String url, String request) {
        try {
            return webAddress(new URI(url.strip()), request);
        } catch (URISyntaxException e) {
            throw new SourceException(request + ": employer page '" + url + "' is not an address", e);
        }
    }

    private static URI webAddress(URI uri, String request) {
        String scheme = uri.getScheme();
        if (scheme == null || !SCHEMES.contains(scheme.toLowerCase(Locale.ROOT)) || uri.getHost() == null) {
            throw new SourceException(request + ": employer page '" + uri + "' is not a web address");
        }
        if (LocalHosts.isLocal(uri.getHost())) {
            throw new SourceException(
                    request + ": employer page '" + uri + "' points into this machine or its network");
        }
        return uri;
    }

    private Answer get(URI target, String request) {
        try {
            return client.get()
                    .uri(target)
                    .exchange(
                            (httpRequest, response) -> new Answer(
                                    response.getStatusCode(),
                                    response.getHeaders().getContentType(),
                                    response.getHeaders().getLocation(),
                                    new String(response.getBody().readNBytes(MAX_BODY), StandardCharsets.UTF_8)),
                            false);
        } catch (RestClientException e) {
            throw new SourceException(request + ": employer page " + target + ": " + e.getMessage(), e);
        }
    }

    private record Answer(
            HttpStatusCode status,
            @Nullable MediaType contentType,
            @Nullable URI location,
            String body) {

        String text(URI target, String request) {
            String what = request + ": employer page " + target;
            if (!status.is2xxSuccessful()) {
                throw new SourceException(what + " answered HTTP " + status.value());
            }
            MediaType type = contentType;
            if (type == null
                    || !(type.isCompatibleWith(MediaType.TEXT_HTML)
                            || type.isCompatibleWith(MediaType.APPLICATION_XHTML_XML))) {
                throw new SourceException(what + " is not HTML: " + type);
            }
            return HtmlText.toPlainText(body);
        }

        URI redirectFrom(URI target, String request) {
            URI next = location;
            if (next == null) {
                throw new SourceException(request + ": employer page " + target + " redirects nowhere");
            }
            return target.resolve(next);
        }
    }
}
