package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** The schema of {@code submit_filter} for one batch. */
final class FilterSchema {

    private FilterSchema() {}

    /**
     * Offers the marks the server takes and, as {@code places[].key}, only the keys of the batch's spellings: the
     * vacancy ids of the same call are no keys of places, and the server takes no answer under them.
     */
    static JsonNode of(JsonNode schema, Batch batch) {
        JsonNode offered =
                AnswerWords.offeringMarks(schema, "verdicts", batch.criteria().criteria());
        List<String> keys = batch.places().spellings().stream()
                .map(task -> task.spelling().key())
                .toList();
        if (!keys.isEmpty()) {
            keys.forEach(((ObjectNode) offered.path("properties")
                            .path("places")
                            .path("items")
                            .path("properties")
                            .path("key"))
                    .putArray("enum")::add);
        }
        return offered;
    }
}
