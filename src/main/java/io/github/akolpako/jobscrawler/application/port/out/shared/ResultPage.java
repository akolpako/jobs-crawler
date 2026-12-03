package io.github.akolpako.jobscrawler.application.port.out.shared;

import java.util.List;
import java.util.Objects;

/**
 * One page of a result.
 *
 * @param total items in the whole result, on all pages
 */
public record ResultPage<T>(List<T> items, Paging paging, long total) {

    public ResultPage {
        items = List.copyOf(items);
        Objects.requireNonNull(paging, "paging");
        if (total < 0) {
            throw new IllegalArgumentException("total must not be negative");
        }
    }
}
