package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.domain.run.RequestSearch;
import org.jspecify.annotations.Nullable;

/**
 * The page of search results a request asked for.
 *
 * @param location {@code null} when the source searches the whole country
 * @param page     counted from 1 within its query
 */
public record RunSearchBody(String keywords, @Nullable String location, int page) {

    static @Nullable RunSearchBody from(@Nullable RequestSearch search) {
        return search == null ? null : new RunSearchBody(search.keywords(), search.location(), search.page());
    }
}
