package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * The last answer of a model to a request.
 *
 * @param toolInput  what the model passed to the tool of the answer; {@code null} when it did not call it
 * @param text       the text the model wrote besides, empty when none
 * @param stopReason why the model ended its turn, in the provider's words
 * @param usage      of every call the request took
 * @param raw        the answer as the provider sent it, to hand back to the model when it has to correct it
 */
public record ProviderReply(
        @Nullable JsonNode toolInput, String text, String stopReason, TokenUsage usage, String raw) {

    public ProviderReply {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(stopReason, "stopReason");
        Objects.requireNonNull(usage, "usage");
        Objects.requireNonNull(raw, "raw");
    }

    /**
     * @throws MalformedReplyException when the model did not call the tool of the answer
     */
    public JsonNode answer() {
        return Optional.ofNullable(toolInput)
                .orElseThrow(() -> new MalformedReplyException(
                        "The model ended its turn (" + stopReason + ") without calling the tool of the answer"));
    }
}
