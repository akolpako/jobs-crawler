package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;

/**
 * The employer's logo LinkedIn shows in a card or the top card of a posting: an {@code img} that loads it later from
 * {@code data-delayed-url}, a square {@code company-logo_100_100} on {@code media.licdn.com}. The grey placeholder of
 * {@code data-ghost-url} is not a logo.
 */
final class CompanyLogo {

    private static final String CDN = "https://media.licdn.com/";

    private CompanyLogo() {}

    /** @return {@code null} when {@code scope} shows no company logo */
    static @Nullable String in(@Nullable Element scope) {
        if (scope == null) {
            return null;
        }
        for (Element image : scope.select("img[data-delayed-url]")) {
            String link = image.attr("data-delayed-url").strip();
            if (link.startsWith(CDN) && link.contains("/company-logo_")) {
                return link;
            }
        }
        return null;
    }
}
