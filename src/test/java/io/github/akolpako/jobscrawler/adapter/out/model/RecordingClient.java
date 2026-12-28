package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * A provider that records every request and answers with the tool input it was given, or, without one, with a text
 * and no call of the tool. Every answer uses {@link #USAGE}.
 */
final class RecordingClient implements ProviderClient {

    static final TokenUsage USAGE = new TokenUsage(1_200, 300, 900, 0, 0);

    private final List<ProviderRequest> requests = new ArrayList<>();
    private @Nullable JsonNode input;
    private List<WebPage> pages = List.of();

    void answers(@Nullable JsonNode toolInput) {
        this.input = toolInput;
    }

    void searched(WebPage... found) {
        this.pages = List.of(found);
    }

    ProviderRequest request() {
        return requests.getLast();
    }

    @Override
    public ProviderKind provider() {
        return ProviderKind.ANTHROPIC;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return new ProviderCapabilities(true, true, 30_000);
    }

    @Override
    public List<OfferedModel> models(ProviderAccess access) {
        return List.of();
    }

    @Override
    public List<OfferedModel> modelsQuickly(ProviderAccess access) {
        return List.of();
    }

    @Override
    public ProviderReply send(ProviderAccess access, ProviderRequest request) {
        requests.add(request);
        JsonNode given = input;
        return given == null
                ? new ProviderReply(null, "I think they all pass.", "end_turn", USAGE, "{}")
                : new ProviderReply(given, "", "tool_use", USAGE, "{}", pages, List.of());
    }
}
