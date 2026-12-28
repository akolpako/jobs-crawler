package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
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
 * @param pages      the web pages a search of the request cites or read, of every call it took; empty from a
 *                   provider whose sources the server does not keep
 * @param searchSuggestions HTML a provider asks to be shown with what its search found, as received; untrusted
 */
public record ProviderReply(
        @Nullable JsonNode toolInput,
        String text,
        String stopReason,
        TokenUsage usage,
        String raw,
        List<WebPage> pages,
        List<String> searchSuggestions) {

    public ProviderReply {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(stopReason, "stopReason");
        Objects.requireNonNull(usage, "usage");
        Objects.requireNonNull(raw, "raw");
        pages = List.copyOf(pages);
        searchSuggestions = List.copyOf(searchSuggestions);
    }

    public ProviderReply(
            @Nullable JsonNode toolInput,
            String text,
            String stopReason,
            TokenUsage usage,
            String raw,
            List<WebPage> pages) {
        this(toolInput, text, stopReason, usage, raw, pages, List.of());
    }

    public ProviderReply(@Nullable JsonNode toolInput, String text, String stopReason, TokenUsage usage, String raw) {
        this(toolInput, text, stopReason, usage, raw, List.of());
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
