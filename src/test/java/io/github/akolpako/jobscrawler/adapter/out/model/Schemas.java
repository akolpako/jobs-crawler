package io.github.akolpako.jobscrawler.adapter.out.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The schemas of the tools of the answers, read from the resources as the server reads them. */
public final class Schemas {

    /** The tool of each step of the built-in evaluation and of each call for CV advice. */
    public static final List<String> TOOLS = List.of(
            "submit_filter",
            "submit_filter_check",
            "submit_card_check",
            "submit_rating",
            "save_brief",
            "save_translation",
            "submit_cv_review",
            "submit_cv_fit");

    private Schemas() {}

    /** Every field of the schema by its path, such as {@code .verdicts[].rules[].quote}. */
    public static Set<String> fieldsOf(JsonNode schema) {
        return fieldsOf(schema, "");
    }

    private static Set<String> fieldsOf(JsonNode schema, String prefix) {
        Set<String> fields = new TreeSet<>();
        JsonNode items = schema.path("items");
        if (!items.isMissingNode()) {
            fields.addAll(fieldsOf(items, prefix + "[]"));
        }
        schema.path("anyOf").forEach(shape -> fields.addAll(fieldsOf(shape, prefix)));
        schema.path("properties").properties().forEach(property -> {
            fields.add(prefix + "." + property.getKey());
            fields.addAll(fieldsOf(property.getValue(), prefix + "." + property.getKey()));
        });
        return fields;
    }

    public static JsonNode read(String tool) {
        try (InputStream in = new ClassPathResource("model/reply/" + tool + ".json").getInputStream()) {
            return JsonMapper.builder().build().readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
