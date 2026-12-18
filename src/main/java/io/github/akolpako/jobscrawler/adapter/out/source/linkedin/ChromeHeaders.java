package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import io.github.akolpako.jobscrawler.adapter.out.source.BrowserUserAgent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;

/**
 * The headers one desktop Chrome on a Mac sends when the script of the site's search page fetches a fragment of the
 * same site: a {@code User-Agent} that names Chrome comes with the client hints and fetch metadata Chrome always adds,
 * so the request does not contradict itself. Nothing of a navigation ({@code Upgrade-Insecure-Requests},
 * {@code Sec-Fetch-User}): these addresses are never opened as a page. {@code Accept} is that of a script asking for
 * HTML: the fragment of a posting is served as {@code text/html}.
 *
 * <p>Over HTTP/2 the server sees the order of the headers, so they go in the order of a Chrome fetch:
 * {@code Accept} stands right after {@code User-Agent} because the script sets it (Chrome puts its own default after
 * {@code sec-ch-ua-mobile}), every cookie is a field of its own, and {@code priority} is the last.
 */
final class ChromeHeaders {

    static final String USER_AGENT = BrowserUserAgent.VALUE;
    static final String ACCEPT = "text/html, */*; q=0.01";
    static final String ACCEPT_LANGUAGE = BrowserUserAgent.ACCEPT_LANGUAGE;
    static final String ACCEPT_ENCODING = "gzip, deflate, br, zstd";
    static final String SEC_CH_UA = BrowserUserAgent.SEC_CH_UA;
    /** What Chrome asks for a fetch of a script: urgency 1, incremental. */
    static final String PRIORITY = "u=1, i";

    private ChromeHeaders() {}

    /**
     * The headers of one fetch with their values, in the order Chrome sends them.
     *
     * @param cookies the {@code name=value} pairs; without any there is no {@code Cookie}
     */
    static Map<String, List<String>> of(String referer, List<String> cookies) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        headers.put("sec-ch-ua-platform", List.of("\"macOS\""));
        headers.put(HttpHeaders.USER_AGENT, List.of(USER_AGENT));
        headers.put(HttpHeaders.ACCEPT, List.of(ACCEPT));
        headers.put("sec-ch-ua", List.of(SEC_CH_UA));
        headers.put("sec-ch-ua-mobile", List.of("?0"));
        headers.put("Sec-Fetch-Site", List.of("same-origin"));
        headers.put("Sec-Fetch-Mode", List.of("cors"));
        headers.put("Sec-Fetch-Dest", List.of("empty"));
        headers.put(HttpHeaders.REFERER, List.of(referer));
        headers.put(HttpHeaders.ACCEPT_ENCODING, List.of(ACCEPT_ENCODING));
        headers.put(HttpHeaders.ACCEPT_LANGUAGE, List.of(ACCEPT_LANGUAGE));
        if (!cookies.isEmpty()) {
            headers.put(HttpHeaders.COOKIE, List.copyOf(cookies));
        }
        headers.put("priority", List.of(PRIORITY));
        return headers;
    }
}
