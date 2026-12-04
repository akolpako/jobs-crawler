package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Checks of request data: a JSON body is outside data and can hold anything. */
public final class Requests {

    private Requests() {}

    public static <T> T required(@Nullable T value, String field) {
        if (value == null) {
            throw new InvalidRequestException(RestRefusal.REQUIRED.with(field));
        }
        return value;
    }

    /**
     * Builds domain values from request data and turns their refusals into {@link InvalidRequestException}.
     * A {@link NullPointerException} here comes from a {@code null} inside a list of the request.
     */
    public static <T> T build(RestRefusal invalid, Supplier<T> builder) {
        try {
            return builder.get();
        } catch (InvalidValueException e) {
            throw new InvalidRequestException(invalid.with(e.message()));
        } catch (NullPointerException e) {
            throw new InvalidRequestException(invalid.with(RestRefusal.VALUE_MISSING.with()));
        }
    }

    public static Paging paging(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException(RestRefusal.NEGATIVE_PAGE.with());
        }
        return new Paging(page, size);
    }
}
