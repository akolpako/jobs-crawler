package io.github.akolpako.jobscrawler.domain.run;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What is known of the answer that blocked a run, to tell later how soon and how a site refuses.
 *
 * @param request          the number of the refused request in the run, retries included, counted from 1
 * @param secondsFromStart seconds from the start of the run to the refusal
 * @param headers          the names of the headers of the refusing answer, without their values
 * @param searchPage       the search page the refused request asked for, counted from 1 within its query;
 *                         {@code null} when it was not a search and in a run stored before the page was recorded
 */
public record RunRefusal(
        int request,
        long secondsFromStart,
        List<String> headers,
        @Nullable Integer searchPage) {

    public RunRefusal {
        if (request < 1) {
            throw new IllegalArgumentException("request must be positive: " + request);
        }
        if (secondsFromStart < 0) {
            throw new IllegalArgumentException("secondsFromStart must not be negative: " + secondsFromStart);
        }
        if (searchPage != null && searchPage < 1) {
            throw new IllegalArgumentException("searchPage must be positive: " + searchPage);
        }
        headers = List.copyOf(Objects.requireNonNull(headers, "headers"));
    }
}
