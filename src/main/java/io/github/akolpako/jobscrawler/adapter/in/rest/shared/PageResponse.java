package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import java.util.List;
import java.util.function.Function;

/**
 * One page of a list.
 *
 * @param page  zero-based
 * @param total items on all pages
 */
public record PageResponse<T>(List<T> items, int page, int size, long total) {

    public static <S, T> PageResponse<T> of(ResultPage<S> result, Function<S, T> mapper) {
        return new PageResponse<>(
                result.items().stream().map(mapper).toList(),
                result.paging().page(),
                result.paging().size(),
                result.total());
    }
}
