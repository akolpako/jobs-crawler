package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import org.jspecify.annotations.Nullable;

/**
 * The page of search results a request asked for.
 *
 * @param location {@code null} when the source searches the whole country
 * @param page     counted from 1 within its query
 */
public record RequestSearch(String keywords, @Nullable String location, int page) {

    public RequestSearch {
        Texts.requireNonBlank(keywords, "keywords");
        if (page < 1) {
            throw new IllegalArgumentException("page must be positive: " + page);
        }
    }
}
