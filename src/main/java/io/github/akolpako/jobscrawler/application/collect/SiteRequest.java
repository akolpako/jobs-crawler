package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestSearch;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * One request of a run to its source: how to send it, what the record names it by and how it reads the answer.
 *
 * @param target {@code page=2} for a search, the posting's id
 * @param search {@code null} when the request is not a search
 * @param send   sends one attempt
 * @param gone   whether the answer says that the site no longer has the posting
 * @param found  the cards of the answer; empty when the request is not a search
 */
record SiteRequest<T>(
        RequestEndpoint endpoint,
        String target,
        @Nullable RequestSearch search,
        Supplier<T> send,
        Predicate<T> gone,
        Function<T, Optional<Integer>> found) {

    /** @param page counted from 1 within the query */
    static SiteRequest<SearchPage> search(SearchQuery query, int page, Supplier<SearchPage> send) {
        return new SiteRequest<>(
                RequestEndpoint.SEARCH,
                "page=" + page,
                new RequestSearch(query.keywords(), query.location(), page),
                send,
                answer -> false,
                answer -> Optional.of(answer.cards().size()));
    }

    static <T> SiteRequest<T> posting(String externalId, Supplier<T> send, Predicate<T> gone) {
        return new SiteRequest<>(RequestEndpoint.POSTING, externalId, null, send, gone, answer -> Optional.empty());
    }
}
