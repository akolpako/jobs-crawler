package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/**
 * The headers one desktop Chrome on a Mac sends when the script of the site's search page fetches a fragment of the
 * same site: a {@code User-Agent} that names Chrome comes with the client hints and fetch metadata Chrome always adds,
 * so the request does not contradict itself. Nothing of a navigation ({@code Upgrade-Insecure-Requests},
 * {@code Sec-Fetch-User}): these addresses are never opened as a page. {@code Accept} is that of a script asking for
 * HTML: the fragment of a posting is served as {@code text/html}.
 *
 * <p>Over HTTP/2 the server sees the order of the headers, so they go in the order of the {@code chrome152_macos}
 * profile of curl-impersonate. {@code priority} is not sent: no published capture of a Chrome fetch confirms its
 * value.
 */
final class ChromeHeaders {

    static final String VERSION = "158";
    static final String USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/" + VERSION + ".0.0.0 Safari/537.36";
    static final String ACCEPT = "text/html, */*; q=0.01";
    static final String ACCEPT_LANGUAGE = "en-US,en;q=0.9,de;q=0.8";
    static final String ACCEPT_ENCODING = "gzip, deflate, br, zstd";
    /**
     * Chromium derives the GREASE brand, its version and the order of the brands from the major version
     * ({@code GenerateBrandVersionList} in {@code components/embedder_support/user_agent_utils.cc}): for 158 the
     * brand is {@code Not.A/Brand}, version 24, second of three.
     */
    static final String SEC_CH_UA = "\"Chromium\";v=\"" + VERSION + "\", \"Not.A/Brand\";v=\"24\", "
            + "\"Google Chrome\";v=\"" + VERSION + "\"";

    /** What comes before {@code Referer}. */
    private static final List<Map.Entry<String, String>> BEFORE_REFERER = List.of(
            Map.entry("sec-ch-ua", SEC_CH_UA),
            Map.entry("sec-ch-ua-mobile", "?0"),
            Map.entry("sec-ch-ua-platform", "\"macOS\""),
            Map.entry(HttpHeaders.USER_AGENT, USER_AGENT),
            Map.entry(HttpHeaders.ACCEPT, ACCEPT),
            Map.entry("Sec-Fetch-Site", "same-origin"),
            Map.entry("Sec-Fetch-Mode", "cors"),
            Map.entry("Sec-Fetch-Dest", "empty"));

    private static final List<Map.Entry<String, String>> AFTER_REFERER = List.of(
            Map.entry(HttpHeaders.ACCEPT_ENCODING, ACCEPT_ENCODING),
            Map.entry(HttpHeaders.ACCEPT_LANGUAGE, ACCEPT_LANGUAGE));

    /** Sent with every request, whatever its {@code Referer} and cookies. */
    static final List<Map.Entry<String, String>> ALWAYS = concat(BEFORE_REFERER, AFTER_REFERER);

    private ChromeHeaders() {}

    /**
     * The headers of one fetch, in the order Chrome sends them.
     *
     * @param cookie the {@code Cookie} value; {@code null} when the session holds none
     */
    static List<Map.Entry<String, String>> of(String referer, @Nullable String cookie) {
        List<Map.Entry<String, String>> headers = new ArrayList<>(BEFORE_REFERER);
        headers.add(Map.entry(HttpHeaders.REFERER, referer));
        headers.addAll(AFTER_REFERER);
        if (cookie != null) {
            headers.add(Map.entry(HttpHeaders.COOKIE, cookie));
        }
        return List.copyOf(headers);
    }

    private static List<Map.Entry<String, String>> concat(
            List<Map.Entry<String, String>> first, List<Map.Entry<String, String>> second) {
        List<Map.Entry<String, String>> all = new ArrayList<>(first);
        all.addAll(second);
        return List.copyOf(all);
    }
}
