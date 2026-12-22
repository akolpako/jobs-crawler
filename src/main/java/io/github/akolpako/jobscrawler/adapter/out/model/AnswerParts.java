package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * An answer read item by item, so that a fault in one item costs none of the others: what is in the shape asked for,
 * the items that are not, each with the item itself to log, and the items that do not say what they are about.
 */
record AnswerParts<T>(List<T> valid, List<Slip> invalid, List<JsonNode> unnamed) {

    AnswerParts {
        valid = List.copyOf(valid);
        invalid = List.copyOf(invalid);
        unnamed = List.copyOf(unnamed);
    }

    /**
     * @param id      of the vacancy or the claim, or the key of the spelling the item is about
     * @param problem names it
     */
    record Slip(String id, String problem, JsonNode item) {}

    /** What the items of a list are about: the word for it and the field that names it. */
    enum Subject {
        VACANCY("Vacancy", "vacancyId"),
        PLACE("Place", "key"),
        CLAIM("Claim", "claim");

        private final String word;
        private final String field;

        Subject(String word, String field) {
            this.word = word;
            this.field = field;
        }
    }

    /** Reads each item alone. */
    static <T> AnswerParts<T> read(@Nullable List<JsonNode> items, Subject subject, Function<JsonNode, T> read) {
        List<T> valid = new ArrayList<>();
        List<Slip> invalid = new ArrayList<>();
        List<JsonNode> unnamed = new ArrayList<>();
        for (JsonNode item : items == null ? List.<JsonNode>of() : items) {
            JsonNode id = item.path(subject.field);
            if (!id.isString() || id.asString().isBlank()) {
                unnamed.add(item);
                continue;
            }
            String about = subject.word + " " + id.asString() + ": ";
            try {
                valid.add(read.apply(item));
            } catch (InvalidValueException | MalformedReplyException e) {
                invalid.add(new Slip(id.asString(), about + e.getMessage(), item));
            } catch (JacksonException e) {
                invalid.add(new Slip(
                        id.asString(), about + "it does not follow the schema: " + e.getOriginalMessage(), item));
            }
        }
        return new AnswerParts<>(valid, invalid, unnamed);
    }
}
