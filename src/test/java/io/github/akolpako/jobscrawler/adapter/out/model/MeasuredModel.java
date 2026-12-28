package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.adapter.out.model.anthropic.LiveAnthropic;
import io.github.akolpako.jobscrawler.adapter.out.model.gemini.LiveGemini;
import io.github.akolpako.jobscrawler.adapter.out.model.openai.LiveOpenAi;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The evaluation of the server over a provider, with every answer kept as the provider gave it and every call paid
 * from a {@link Purse}. It keeps the traffic, not the calls of the port, so that it works on a server whose port knows
 * fewer calls.
 */
public final class MeasuredModel {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final List<Exchange> exchanges = new CopyOnWriteArrayList<>();
    private final ProviderKind provider;
    private final EvaluationModel evaluation;

    /** The model behind any client of a provider. */
    public MeasuredModel(ProviderClient provider, Purse purse) {
        this.provider = provider.provider();
        this.evaluation =
                new ModelEvaluation(new ProviderClients(List.of(new PaidClient(provider, purse, exchanges))), JSON);
    }

    /** The model of the real provider. */
    public static MeasuredModel live(ProviderKind provider, Purse purse) {
        return new MeasuredModel(
                switch (provider) {
                    case ANTHROPIC -> LiveAnthropic.client(JSON);
                    case OPENAI -> LiveOpenAi.client(JSON);
                    case GEMINI -> LiveGemini.client(JSON);
                },
                purse);
    }

    public ProviderKind provider() {
        return provider;
    }

    public EvaluationModel evaluation() {
        return evaluation;
    }

    /** The answers so far, in the order they came. */
    public List<Exchange> exchanges() {
        return List.copyOf(exchanges);
    }

    /** What pays for the calls. */
    public interface Purse {

        /** Called before a call; throws when there is no money left for it. */
        void open(String model);

        /** @param took how long the answer took, with the repeats the client made on its own */
        void paid(String model, TokenUsage usage, Duration took);

        /** The call opened last gave no answer, so what it cost is not known. */
        void failed(Duration took);
    }

    /**
     * One answer of the model.
     *
     * @param tool    the tool the answer was asked through
     * @param message the first message of the request
     * @param input   what the model passed to the tool; {@code null} when it did not call it
     */
    public record Exchange(
            String tool, String message, @Nullable JsonNode input) {}

    private record PaidClient(ProviderClient delegate, Purse purse, List<Exchange> exchanges)
            implements ProviderClient {

        @Override
        public ProviderKind provider() {
            return delegate.provider();
        }

        @Override
        public ProviderCapabilities capabilities() {
            return delegate.capabilities();
        }

        @Override
        public List<OfferedModel> models(ProviderAccess access) {
            return delegate.models(access);
        }

        @Override
        public List<OfferedModel> modelsQuickly(ProviderAccess access) {
            return delegate.modelsQuickly(access);
        }

        @Override
        public ProviderReply send(ProviderAccess access, ProviderRequest request) {
            purse.open(request.model());
            long start = System.nanoTime();
            boolean answered = false;
            try {
                ProviderReply reply = delegate.send(access, request);
                answered = true;
                purse.paid(request.model(), reply.usage(), since(start));
                exchanges.add(new Exchange(
                        request.tool().name(), request.turns().getFirst().text(), reply.toolInput()));
                return reply;
            } finally {
                if (!answered) {
                    purse.failed(since(start));
                }
            }
        }

        private static Duration since(long start) {
            return Duration.ofNanos(System.nanoTime() - start);
        }
    }
}
