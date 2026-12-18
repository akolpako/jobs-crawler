package io.github.akolpako.jobscrawler.adapter.out.source;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;

/**
 * The headers Chrome sends, in its order, with Chrome's own {@code Accept}, so that a {@code User-Agent} naming Chrome comes with the client hints and
 * fetch metadata Chrome always adds and a site with a simple check against bots sees no contradiction.
 * {@code Accept-Encoding} is not sent: the client does not unpack a compressed answer.
 *
 * <p>A page is a navigation the user typed into the address bar. A picture is what an {@code <img>} of another site
 * loads, not a picture opened in the address bar: that navigation would ask with the {@code Accept} of a page, while
 * the server asks for an image; the page that shows it is unknown, so the request is cross-site and carries no
 * {@code Referer}, as under a {@code no-referrer} policy.
 */
final class BrowserHeaders {

    static final List<Map.Entry<String, String>> PAGE = List.of(
            Map.entry("sec-ch-ua", BrowserUserAgent.SEC_CH_UA),
            Map.entry("sec-ch-ua-mobile", "?0"),
            Map.entry("sec-ch-ua-platform", "\"macOS\""),
            Map.entry("Upgrade-Insecure-Requests", "1"),
            Map.entry(HttpHeaders.USER_AGENT, BrowserUserAgent.VALUE),
            Map.entry(
                    HttpHeaders.ACCEPT,
                    "text/html,application/xhtml+xml,application/xml;q=0.9,image/jxl,image/avif,image/webp,image/apng,"
                            + "*/*;q=0.8,application/signed-exchange;v=b3;q=0.7"),
            Map.entry("Sec-Fetch-Site", "none"),
            Map.entry("Sec-Fetch-Mode", "navigate"),
            Map.entry("Sec-Fetch-User", "?1"),
            Map.entry("Sec-Fetch-Dest", "document"),
            Map.entry(HttpHeaders.ACCEPT_LANGUAGE, BrowserUserAgent.ACCEPT_LANGUAGE));

    static final List<Map.Entry<String, String>> IMAGE = List.of(
            Map.entry("sec-ch-ua-platform", "\"macOS\""),
            Map.entry(HttpHeaders.USER_AGENT, BrowserUserAgent.VALUE),
            Map.entry("sec-ch-ua", BrowserUserAgent.SEC_CH_UA),
            Map.entry("sec-ch-ua-mobile", "?0"),
            Map.entry(HttpHeaders.ACCEPT, "image/jxl,image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"),
            Map.entry("Sec-Fetch-Site", "cross-site"),
            Map.entry("Sec-Fetch-Mode", "no-cors"),
            Map.entry("Sec-Fetch-Dest", "image"),
            Map.entry(HttpHeaders.ACCEPT_LANGUAGE, BrowserUserAgent.ACCEPT_LANGUAGE));

    private BrowserHeaders() {}
}
