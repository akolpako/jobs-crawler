package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import tools.jackson.databind.JsonNode;

class ReplySchemaTest {

    private static final List<String> TOOLS = Schemas.TOOLS;

    private static List<JsonNode> nodesOf(JsonNode schema) {
        List<JsonNode> nodes = new ArrayList<>();
        collect(schema, nodes);
        return nodes;
    }

    private static void collect(JsonNode node, List<JsonNode> nodes) {
        if (node.isObject()) {
            nodes.add(node);
        }
        node.values().forEach(child -> collect(child, nodes));
    }

    private static List<JsonNode> objectsOf(JsonNode schema) {
        return nodesOf(schema).stream()
                .filter(node -> "object".equals(node.path("type").asString("")))
                .toList();
    }

    @ParameterizedTest
    @FieldSource("TOOLS")
    void schema_everyObject_allowsNoOtherProperties(String tool) {
        assertThat(objectsOf(Schemas.read(tool)))
                .isNotEmpty()
                .allSatisfy(
                        object -> assertThat(object.path("additionalProperties").isBoolean()
                                        && !object.path("additionalProperties").asBoolean())
                                .as("additionalProperties of %s", object)
                                .isTrue());
    }

    @ParameterizedTest
    @FieldSource("TOOLS")
    void schema_requiredFields_areProperties(String tool) {
        assertThat(objectsOf(Schemas.read(tool)))
                .allSatisfy(object -> assertThat(object.path("properties").propertyNames())
                        .containsAll(object.path("required")
                                .valueStream()
                                .map(JsonNode::asString)
                                .toList()));
    }

    @ParameterizedTest
    @FieldSource("TOOLS")
    void schema_usesOnlyWhatStrictModeTakes(String tool) {
        assertThat(nodesOf(Schemas.read(tool))).allSatisfy(node -> {
            assertThat(node.has("oneOf")).as("oneOf in %s", node).isFalse();
            assertThat(node.path("minItems").asInt(0))
                    .as("minItems in %s", node)
                    .isLessThanOrEqualTo(1);
        });
    }

    @Test
    void submitFilterCheck_answer_requiresItsFieldsInTheOrderOfTheGuide() {
        JsonNode answer = Schemas.read("submit_filter_check")
                .path("properties")
                .path("claims")
                .path("items");

        assertThat(answer.path("required").valueStream().map(JsonNode::asString))
                .containsExactly("claim", "states", "failCase", "breaks");
        assertThat(answer.path("properties").propertyNames()).containsExactly("claim", "states", "failCase", "breaks");
    }

    @Test
    void submitRating_ratingItem_requiresEveryFieldOfARatingAndOfARejection() {
        assertThat(Schemas.read("submit_rating")
                        .path("properties")
                        .path("ratings")
                        .path("items")
                        .path("required")
                        .valueStream()
                        .map(JsonNode::asString))
                .containsExactly("vacancyId", "verdict", "reject", "plus", "minus", "summary", "minusQuotes");
    }

    @Test
    void submitRating_ratingItem_asksForTheVerdictAndItsRejectionBeforeTheRating() {
        assertThat(Schemas.read("submit_rating")
                        .path("properties")
                        .path("ratings")
                        .path("items")
                        .path("properties")
                        .propertyNames())
                .startsWith("vacancyId", "verdict", "reject");
    }

    @Test
    void submitRating_reject_isTheRuleWithItsQuoteOrNull() {
        JsonNode shapes = Schemas.read("submit_rating")
                .path("properties")
                .path("ratings")
                .path("items")
                .path("properties")
                .path("reject")
                .path("anyOf");

        assertThat(shapes.valueStream().map(shape -> shape.path("type").asString()))
                .containsExactly("object", "null");
        assertThat(shapes.path(0).path("required").valueStream().map(JsonNode::asString))
                .containsExactly("criterion", "quote");
    }
}
