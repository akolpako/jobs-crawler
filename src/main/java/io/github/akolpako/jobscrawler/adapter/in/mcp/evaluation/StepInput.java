package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import org.jspecify.annotations.Nullable;

/** A step of a path to a place: a known place by its id, or a place by its kind. */
record StepInput(
        @JsonPropertyDescription("The id of a known place; alone in the step") @Nullable
        String id,

        @JsonPropertyDescription("country, region, city or district; without id") @Nullable
        String kind,

        @JsonPropertyDescription("ISO 3166 code of a country (CH) or ISO 3166-2 code of a region (CH-ZG)") @Nullable
        String code,

        @JsonPropertyDescription("The name as in the country itself (Genève, Zürich); not for a country") @Nullable
        String name) {

    PlaceStep toStep() {
        String kindKey = kind;
        return new PlaceStep(id, kindKey == null ? null : McpKeys.parse(PlaceKind.class, kindKey, "kind"), code, name);
    }
}
