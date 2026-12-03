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
            throw new InvalidRequestException(field + " is required");
        }
        return value;
    }

    /**
     * Builds domain values from request data and turns their refusals into {@link InvalidRequestException}.
     * A {@link NullPointerException} here comes from a {@code null} inside a list of the request.
     */
    public static <T> T build(String what, Supplier<T> builder) {
        try {
            return builder.get();
        } catch (InvalidValueException | NullPointerException e) {
            String reason = e.getMessage() == null ? "a value is missing" : e.getMessage();
            throw new InvalidRequestException("Invalid " + what + ": " + reason);
        }
    }

    public static Paging paging(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("page must not be negative");
        }
        return new Paging(page, size);
    }
}
