package io.github.akolpako.jobscrawler.adapter.out.model.openai;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class StrictSchemaTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String SCHEMA = """
            {"type": "object", "additionalProperties": false, "required": ["id"], "properties": {
              "id": {"type": "string"},
              "note": {"type": "string"},
              "band": {"type": "string", "enum": ["low", "high"]},
              "rating": {"anyOf": [{"type": "object", "additionalProperties": false, "required": [],
                                    "properties": {"value": {"type": "number"}}}]},
              "flags": {"type": "array", "items": {"type": "object", "additionalProperties": false,
                        "required": ["fact"], "properties": {"fact": {"type": "string"},
                                                             "month": {"type": ["string", "null"]}}}}}}""";

    @ParameterizedTest
    @ValueSource(
            strings = {
                "save_brief",
                "save_translation",
                "submit_card_check",
                "submit_cv_fit",
                "submit_cv_review",
                "submit_filter",
                "submit_filter_check",
                "submit_rating"
            })
    void of_replySchema_requiresEveryPropertyAndClosesEveryObject(String tool) {
        JsonNode strict = StrictSchema.of(reply(tool));

        assertThat(objects(strict)).isNotEmpty().allSatisfy(object -> {
            assertThat(names(object.path("required")))
                    .containsExactlyInAnyOrderElementsOf(
                            object.path("properties").propertyNames());
            assertThat(object.path("additionalProperties").asBoolean(true)).isFalse();
        });
    }

    @Test
    void of_optionalProperties_allowsNull() {
        JsonNode strict = StrictSchema.of(JSON.readTree(SCHEMA)).path("properties");

        assertThat(strict.path("id").path("type")).isEqualTo(JSON.readTree("\"string\""));
        assertThat(strict.path("note").path("type")).isEqualTo(JSON.readTree("[\"string\", \"null\"]"));
        assertThat(strict.path("band").path("enum")).isEqualTo(JSON.readTree("[\"low\", \"high\", null]"));
        assertThat(strict.path("rating").path("anyOf").path(1)).isEqualTo(JSON.readTree("{\"type\": \"null\"}"));
    }

    @Test
    void of_anySchema_leavesItAsItWas() {
        JsonNode schema = JSON.readTree(SCHEMA);

        StrictSchema.of(schema);

        assertThat(schema).isEqualTo(JSON.readTree(SCHEMA));
    }

    @Test
    void dropAbsent_nullOfOptionalProperty_isTakenOut() {
        JsonNode answer = JSON.readTree("""
                {"id": "1", "note": null, "band": "low", "rating": {"value": null},
                 "flags": [{"fact": "Layoffs", "month": null}]}""");

        StrictSchema.dropAbsent(answer, JSON.readTree(SCHEMA));

        assertThat(answer).isEqualTo(JSON.readTree("""
                {"id": "1", "band": "low", "rating": {}, "flags": [{"fact": "Layoffs"}]}"""));
    }

    private static JsonNode reply(String tool) {
        try {
            return JSON.readTree(
                    new ClassPathResource("model/reply/" + tool + ".json").getContentAsString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Every schema of an object with properties, at any depth. */
    private static List<JsonNode> objects(JsonNode schema) {
        List<JsonNode> found = new ArrayList<>();
        if (schema.has("properties")) {
            found.add(schema);
        }
        schema.forEach(child -> found.addAll(objects(child)));
        return found;
    }

    private static List<String> names(JsonNode array) {
        List<String> names = new ArrayList<>();
        array.forEach(name -> names.add(name.stringValue()));
        return names;
    }
}
