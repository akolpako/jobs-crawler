package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * One GET for a logo or a company's home page. The link comes from a site's answer or from the agent's web search, so
 * only web addresses are followed, a few redirects at most, and none that names this machine or its local network by
 * name or number; the body is read up to a limit. Whatever goes wrong is a {@link LogoRefusedException} with the
 * reason: no answer in time, 408, 429 and 5xx are temporary, the rest is final. The cookies an answer with a redirect
 * sets go on to the next steps of the same call ({@link RedirectCookies}); nothing is kept between calls.
 */
final class GuardedGet {

    private static final int MAX_REDIRECTS = 3;
    private static final Set<String> SCHEMES = Set.of("http", "https");

    private final RestClient client;

    GuardedGet(RestClient.Builder builder) {
        this.client = builder.clone().build();
    }

    /**
     * @param headers  the headers of a browser, in their order: {@link BrowserHeaders}
     * @param maxBytes the body is read up to this many bytes, the rest is left unread
     * @return the address answered after redirects with the body
     */
    Fetched get(String link, List<Map.Entry<String, String>> headers, int maxBytes) {
        URI target = webAddress(link);
        RedirectCookies cookies = new RedirectCookies();
        for (int redirects = 0; ; redirects++) {
            Answer answer = exchange(target, headers, cookies.header(target).orElse(null), maxBytes);
            if (!answer.status().is3xxRedirection()) {
                return answer.fetched(target);
            }
            if (redirects == MAX_REDIRECTS) {
                throw new LogoRefusedException(target + " redirects too often");
            }
            URI next = answer.location();
            if (next == null) {
                throw new LogoRefusedException(target + " redirects nowhere");
            }
            cookies.store(target, answer.setCookies());
            target = webAddress(target.resolve(next).toString());
        }
    }

    static URI webAddress(String link) {
        URI uri;
        try {
            uri = new URI(link.strip());
        } catch (URISyntaxException e) {
            throw new LogoRefusedException("'" + link + "' is not a web address", e);
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || !SCHEMES.contains(scheme.toLowerCase(Locale.ROOT)) || host == null) {
            throw new LogoRefusedException("'" + link + "' is not a web address");
        }
        if (isLocal(host)) {
            throw new LogoRefusedException("'" + link + "' points into this machine or its network");
        }
        return uri;
    }

    /** By name or by number only: the name is not looked up, so a test asks no DNS. */
    private static boolean isLocal(String host) {
        String name = host.toLowerCase(Locale.ROOT);
        if (name.equals("localhost")
                || name.endsWith(".localhost")
                || name.endsWith(".local")
                || name.endsWith(".internal")) {
            return true;
        }
        if (!isAddress(name)) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(name);
            return address.isLoopbackAddress()
                    || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress()
                    || address.isAnyLocalAddress()
                    || address.isMulticastAddress();
        } catch (IOException e) {
            return true;
        }
    }

    private static boolean isAddress(String host) {
        return host.startsWith("[") || host.chars().allMatch(c -> c == '.' || Character.isDigit(c));
    }

    private Answer exchange(
            URI target, List<Map.Entry<String, String>> headers, @Nullable String cookie, int maxBytes) {
        try {
            return client.get()
                    .uri(target)
                    .headers(request -> {
                        headers.forEach(header -> request.add(header.getKey(), header.getValue()));
                        if (cookie != null) {
                            request.add(HttpHeaders.COOKIE, cookie);
                        }
                    })
                    .exchange(
                            (request, response) -> new Answer(
                                    response.getStatusCode(),
                                    response.getHeaders().getLocation(),
                                    response.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE),
                                    readLimited(response.getBody(), maxBytes)),
                            false);
        } catch (RestClientException e) {
            throw new LogoRefusedException(target + " could not be reached: " + e.getMessage(), true, e);
        }
    }

    private static byte[] readLimited(InputStream body, int maxBytes) throws IOException {
        return body.readNBytes(maxBytes);
    }

    /** @param address where the answer came from, after redirects */
    record Fetched(URI address, byte[] body) {}

    private record Answer(HttpStatusCode status, @Nullable URI location, List<String> setCookies, byte[] body) {

        private static final int REQUEST_TIMEOUT = 408;
        private static final int TOO_MANY_REQUESTS = 429;

        Fetched fetched(URI target) {
            if (!status.is2xxSuccessful()) {
                boolean temporary = status.is5xxServerError()
                        || status.value() == TOO_MANY_REQUESTS
                        || status.value() == REQUEST_TIMEOUT;
                throw new LogoRefusedException(target + " answered HTTP " + status.value(), temporary, null);
            }
            return new Fetched(target, body);
        }
    }
}
