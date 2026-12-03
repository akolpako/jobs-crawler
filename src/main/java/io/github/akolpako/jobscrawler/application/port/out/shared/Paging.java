package io.github.akolpako.jobscrawler.application.port.out.shared;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;

/**
 * Which page of a result to return.
 *
 * @param page zero-based page number
 * @param size items per page
 */
public record Paging(int page, int size) {

    public Paging {
        if (page < 0 || size < 1) {
            throw new InvalidValueException("page must not be negative and size must be positive");
        }
    }

    /** Items before this page. */
    public long offset() {
        return (long) page * size;
    }
}
