package io.github.akolpako.jobscrawler.adapter.out.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * An answer read item by item: what is in the shape asked for, and the items on a vacancy that are not, each with the
 * item itself to log.
 */
record AnswerParts<T>(List<T> valid, List<Slip> invalid) {

    AnswerParts {
        valid = List.copyOf(valid);
        invalid = List.copyOf(invalid);
    }

    /** @param problem names the vacancy */
    record Slip(String vacancyId, String problem, Object item) {}

    /**
     * Reads each item alone. An item without a vacancy id fails the whole answer, since nothing can say which vacancy
     * its problem is about.
     */
    static <J, T> AnswerParts<T> read(List<J> items, Function<J, String> idOf, Function<J, T> read) {
        List<T> valid = new ArrayList<>();
        List<Slip> invalid = new ArrayList<>();
        for (J item : items) {
            String id = idOf.apply(item);
            try {
                valid.add(read.apply(item));
            } catch (MalformedReplyException e) {
                invalid.add(new Slip(id, String.valueOf(e.getMessage()), item));
            }
        }
        return new AnswerParts<>(valid, invalid);
    }
}
