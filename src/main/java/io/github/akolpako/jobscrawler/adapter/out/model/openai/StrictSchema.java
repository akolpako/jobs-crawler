package io.github.akolpako.jobscrawler.adapter.out.model.openai;

import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The strict mode of OpenAI wants every property of an object in {@code required}, so an optional one of a schema of
 * an answer is sent as required and nullable, and the {@code null} the model then gives for it is taken out of its
 * answer, which reads as the schema it was asked for says.
 */
final class StrictSchema {

    private StrictSchema() {}

    static JsonNode of(JsonNode schema) {
        JsonNode strict = schema.deepCopy();
        tighten(strict);
        return strict;
    }

    /** Takes out of {@code answer}, in place, the {@code null}s of the properties {@code schema} does not require. */
    static void dropAbsent(JsonNode answer, JsonNode schema) {
        if (answer instanceof ArrayNode array) {
            JsonNode items = shape(schema, "items").path("items");
            array.forEach(element -> dropAbsent(element, items));
            return;
        }
        if (!(answer instanceof ObjectNode object)) {
            return;
        }
        JsonNode shape = shape(schema, "properties");
        Set<String> required = names(shape.path("required"));
        shape.path("properties").properties().forEach(property -> {
            JsonNode value = object.get(property.getKey());
            if (value == null) {
                return;
            }
            if (value.isNull() && !required.contains(property.getKey())) {
                object.remove(property.getKey());
                return;
            }
            dropAbsent(value, property.getValue());
        });
    }

    /** The schema itself, or the branch of its {@code anyOf} that has {@code keyword}. */
    private static JsonNode shape(JsonNode schema, String keyword) {
        for (JsonNode branch : schema.path("anyOf")) {
            if (branch.has(keyword)) {
                return branch;
            }
        }
        return schema;
    }

    private static void tighten(JsonNode schema) {
        schema.path("anyOf").forEach(StrictSchema::tighten);
        if (schema.has("items")) {
            tighten(schema.path("items"));
        }
        if (!(schema instanceof ObjectNode object) || !(schema.get("properties") instanceof ObjectNode properties)) {
            return;
        }
        Set<String> required = names(schema.path("required"));
        ArrayNode all = object.putArray("required");
        properties.properties().forEach(property -> {
            all.add(property.getKey());
            tighten(property.getValue());
            if (!required.contains(property.getKey()) && property.getValue() instanceof ObjectNode optional) {
                allowNull(optional);
            }
        });
    }

    private static void allowNull(ObjectNode schema) {
        if (schema.get("anyOf") instanceof ArrayNode branches) {
            if (branches.valueStream().noneMatch(branch -> "null".equals(type(branch)))) {
                branches.addObject().put("type", "null");
            }
            return;
        }
        String type = type(schema);
        if (type == null || "null".equals(type)) {
            return;
        }
        schema.putArray("type").add(type).add("null");
        if (schema.get("enum") instanceof ArrayNode values) {
            values.addNull();
        }
    }

    private static @Nullable String type(JsonNode schema) {
        return OpenAiClient.string(schema.path("type"));
    }

    private static Set<String> names(JsonNode array) {
        Set<String> names = new HashSet<>();
        array.forEach(name -> names.add(name.stringValue()));
        return names;
    }
}
