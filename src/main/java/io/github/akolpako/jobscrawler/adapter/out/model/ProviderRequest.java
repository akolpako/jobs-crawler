package io.github.akolpako.jobscrawler.adapter.out.model;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One request to a model.
 *
 * @param webSearches how many web searches the model may make; {@code null} for none
 */
public record ProviderRequest(
        String model,
        List<SystemBlock> system,
        List<ProviderTurn> turns,
        ReplyTool tool,
        @Nullable Integer webSearches,
        int maxTokens) {

    public ProviderRequest {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(tool, "tool");
        system = List.copyOf(system);
        turns = List.copyOf(turns);
        if (turns.isEmpty()) {
            throw new IllegalArgumentException("a request needs a message");
        }
        if (maxTokens < 1) {
            throw new IllegalArgumentException("maxTokens is not positive: " + maxTokens);
        }
    }
}
