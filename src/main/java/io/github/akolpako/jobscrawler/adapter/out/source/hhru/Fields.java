package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/** Fields of the site's JSON, read strictly by type: a field of another type counts as missing. */
final class Fields {

    private Fields() {}

    static @Nullable JsonNode object(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        return child != null && child.isObject() ? child : null;
    }

    static @Nullable JsonNode array(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        return child != null && child.isArray() ? child : null;
    }

    /** Stripped; {@code null} when missing or blank. */
    static @Nullable String string(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        if (child == null || !child.isString() || child.stringValue().isBlank()) {
            return null;
        }
        return child.stringValue().strip();
    }

    static @Nullable Long whole(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        return child != null && child.isIntegralNumber() && child.canConvertToLong() ? child.longValue() : null;
    }

    static @Nullable Boolean flag(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        return child != null && child.isBoolean() ? child.booleanValue() : null;
    }

    /**
     * The forms of work as the site writes them, joined by a comma: a list of words on the page of a vacancy, a list
     * of objects with such a list on a card.
     *
     * @return {@code null} when none is given
     */
    static @Nullable String workFormats(JsonNode vacancy) {
        JsonNode formats = array(vacancy, "workFormats");
        if (formats == null) {
            return null;
        }
        List<String> words = new ArrayList<>();
        for (JsonNode format : formats) {
            JsonNode inner = array(format, "workFormatsElement");
            for (JsonNode word : inner == null ? List.of(format) : inner) {
                if (word.isString() && !word.stringValue().isBlank()) {
                    words.add(word.stringValue().strip());
                }
            }
        }
        return words.isEmpty() ? null : String.join(", ", words);
    }
}
