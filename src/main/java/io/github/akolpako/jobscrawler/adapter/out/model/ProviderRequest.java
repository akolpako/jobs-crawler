package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One request to a model.
 *
 * @param webSearches how many web searches the model may make; {@code null} for none
 * @param cancel      whether the caller gave the request up, asked while the client waits to send it again
 * @param timeout     how long the answer may take with every attempt to get it; {@code null} for the client's own time
 *                    for each attempt
 */
public record ProviderRequest(
        String model,
        @Nullable Effort effort,
        List<SystemBlock> system,
        List<ProviderTurn> turns,
        ReplyTool tool,
        @Nullable Integer webSearches,
        int maxTokens,
        CallCancel cancel,
        @Nullable Duration timeout) {

    public ProviderRequest {
        Objects.requireNonNull(cancel, "cancel");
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

    /** A request with the client's own time for each attempt. */
    public ProviderRequest(
            String model,
            @Nullable Effort effort,
            List<SystemBlock> system,
            List<ProviderTurn> turns,
            ReplyTool tool,
            @Nullable Integer webSearches,
            int maxTokens,
            CallCancel cancel) {
        this(model, effort, system, turns, tool, webSearches, maxTokens, cancel, null);
    }

    public ProviderRequest withCancel(CallCancel cancel) {
        return new ProviderRequest(model, effort, system, turns, tool, webSearches, maxTokens, cancel, timeout);
    }

    public ProviderRequest withTimeout(Duration timeout) {
        return new ProviderRequest(model, effort, system, turns, tool, webSearches, maxTokens, cancel, timeout);
    }
}
