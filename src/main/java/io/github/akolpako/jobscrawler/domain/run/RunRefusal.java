package io.github.akolpako.jobscrawler.domain.run;

import java.util.List;
import java.util.Objects;

/**
 * What is known of the answer that blocked a run, to tell later how soon and how a site refuses.
 *
 * @param request          the number of the refused request in the run, retries included, counted from 1
 * @param secondsFromStart seconds from the start of the run to the refusal
 * @param headers          the names of the headers of the refusing answer, without their values
 */
public record RunRefusal(int request, long secondsFromStart, List<String> headers) {

    public RunRefusal {
        if (request < 1) {
            throw new IllegalArgumentException("request must be positive: " + request);
        }
        if (secondsFromStart < 0) {
            throw new IllegalArgumentException("secondsFromStart must not be negative: " + secondsFromStart);
        }
        headers = List.copyOf(Objects.requireNonNull(headers, "headers"));
    }
}
