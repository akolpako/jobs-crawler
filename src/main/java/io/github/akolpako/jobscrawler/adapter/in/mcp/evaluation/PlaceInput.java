package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** The agent's answer on a spelling of its batch: places, remote work, unsure or ambiguous. */
record PlaceInput(
        @JsonPropertyDescription("The key of a spelling of the batch, from places[].key")
        String key,

        @JsonPropertyDescription("One path per place the spelling names, most often one. A path is a known place "
                + "alone, [{id}], or steps from the country down, [{kind: country, code: CH}, {kind: region, code: "
                + "CH-ZG, name: Zug}, {kind: city, name: Cham}], or from a known place down, [{id}, {kind: city, "
                + "name: Cham}]")
        @Nullable
        List<List<StepInput>> paths,

        @JsonPropertyDescription("true when the spelling means remote work") @Nullable
        Boolean remote,

        @JsonPropertyDescription("true when you do not know where it is") @Nullable
        Boolean unsure,

        @JsonPropertyDescription(
                "true when the name is in several regions and neither the spelling nor the " + "example says which")
        @Nullable
        Boolean ambiguous) {

    /** @throws InvalidValueException when the answer is not exactly one of the four, or a step is incomplete */
    SpellingAnswer toAnswer() {
        List<List<StepInput>> given = paths;
        boolean located = given != null && !given.isEmpty();
        long answers = Stream.of(
                        located,
                        Boolean.TRUE.equals(remote),
                        Boolean.TRUE.equals(unsure),
                        Boolean.TRUE.equals(ambiguous))
                .filter(Boolean::booleanValue)
                .count();
        if (answers != 1) {
            throw new InvalidValueException(McpRefusal.ONE_PLACE_ANSWER.with());
        }
        return new SpellingAnswer(Objects.requireNonNull(key, "key"), answer(given));
    }

    private PlaceAnswer.OfAgent answer(@Nullable List<List<StepInput>> given) {
        if (given != null && !given.isEmpty()) {
            return new PlaceAnswer.Located(given.stream()
                    .map(path -> path.stream().map(StepInput::toStep).toList())
                    .toList());
        }
        if (Boolean.TRUE.equals(remote)) {
            return new PlaceAnswer.Remote();
        }
        return Boolean.TRUE.equals(unsure) ? new PlaceAnswer.Unsure() : new PlaceAnswer.Ambiguous();
    }
}
