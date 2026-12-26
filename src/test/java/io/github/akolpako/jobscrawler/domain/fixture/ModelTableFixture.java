package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.LongPrompt;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StepTokens;
import io.github.akolpako.jobscrawler.domain.model.TierModels;
import io.github.akolpako.jobscrawler.domain.model.TokenPrice;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * A table of Anthropic with the prices and the profile the design estimated the tiers on: Haiku 5.5 $0.10 / $0.50,
 * Sonnet 5.5 $2 / $10, Opus 5.5 $4 / $20 per million tokens, a search $0.01. Each tier lists its target model, then
 * a fallback; {@link #WITHOUT_PRICE_IGNORED} is left out on purpose.
 */
public final class ModelTableFixture {

    public static final String HAIKU = "claude-haiku-5-5";
    public static final String HAIKU_OLD = "claude-haiku-4-5-20251001";
    public static final String SONNET = "claude-sonnet-5-5";
    public static final String OPUS = "claude-opus-5-5";

    public static final String TERRA = "gpt-6.1-terra";

    private static final List<Effort> EFFORTS =
            List.of(Effort.LOW, Effort.MEDIUM, Effort.HIGH, Effort.XHIGH, Effort.MAX);
    public static final String WITHOUT_PRICE_IGNORED = "claude-fable-5-2";

    private Map<ModelTier, TierModels> tiers = new EnumMap<>(Map.of(
            ModelTier.ECONOMY, models(List.of(HAIKU, HAIKU_OLD), List.of(HAIKU, SONNET), List.of(SONNET, OPUS)),
            ModelTier.BALANCED, models(List.of(HAIKU, HAIKU_OLD), List.of(SONNET, OPUS), List.of(OPUS, SONNET)),
            ModelTier.QUALITY, models(List.of(SONNET, HAIKU), List.of(OPUS, SONNET), List.of(OPUS, SONNET))));

    private ModelTableFixture() {}

    /** The effort a model Anthropic offers works at by default; {@code null} for one that knows no levels. */
    public static @Nullable Effort effortOf(String model) {
        return switch (model) {
            case HAIKU, OPUS, "claude-opus-5-6" -> Effort.MEDIUM;
            case SONNET, "claude-sonnet-5" -> Effort.HIGH;
            default -> null;
        };
    }

    public static ModelTableFixture create() {
        return new ModelTableFixture();
    }

    /** A table that prices the models but names none for the tiers. */
    public ModelTableFixture withoutTiers() {
        this.tiers = Map.of();
        return this;
    }

    /** A table of OpenAI with one model, at a price in dollars of 1 and 5 for a million tokens in and out. */
    public static ModelTable openAi() {
        ModelTable anthropic = create().withoutTiers().build();
        return new ModelTable(
                ProviderKind.OPENAI,
                anthropic.pricesAsOf(),
                anthropic.pricesUrl(),
                anthropic.webSearchPer1000(),
                List.of(new KnownModel(
                        TERRA, "GPT-6.1 Terra", "gpt", price("1", "5"), null, true, false, EFFORTS, Effort.MEDIUM)),
                Map.of(),
                Map.of(),
                anthropic.profile());
    }

    public ModelTable build() {
        return new ModelTable(
                ProviderKind.ANTHROPIC,
                LocalDate.parse("2026-12-05"),
                URI.create("https://platform.example.com/pricing"),
                new BigDecimal("10"),
                List.of(
                        new KnownModel(
                                HAIKU,
                                "Claude Haiku 5.5",
                                "haiku",
                                price("0.10", "0.50"),
                                new LongPrompt(100_000, price("0.50", "2.50")),
                                true,
                                false,
                                EFFORTS,
                                Effort.MEDIUM),
                        new KnownModel(
                                HAIKU_OLD,
                                "Claude Haiku 4.5",
                                "haiku",
                                price("1", "5"),
                                null,
                                true,
                                true,
                                List.of(),
                                null),
                        new KnownModel(
                                SONNET,
                                "Claude Sonnet 5.5",
                                "sonnet",
                                price("2", "10"),
                                null,
                                false,
                                false,
                                EFFORTS,
                                Effort.HIGH),
                        new KnownModel(
                                OPUS,
                                "Claude Opus 5.5",
                                "opus",
                                price("4", "20"),
                                null,
                                false,
                                false,
                                EFFORTS,
                                Effort.MEDIUM)),
                tiers,
                Map.of(WITHOUT_PRICE_IGNORED, "an expensive line"),
                new CostProfile(
                        100,
                        40,
                        24,
                        10,
                        40,
                        new StepTokens(1000, 200, 0),
                        new StepTokens(2000, 200, 0),
                        new StepTokens(15000, 1000, 3),
                        new StepTokens(2000, 1500, 0)));
    }

    private static TokenPrice price(String input, String output) {
        BigDecimal in = new BigDecimal(input);
        return new TokenPrice(in, new BigDecimal(output), in.multiply(new BigDecimal("1.25")), in.movePointLeft(1));
    }

    private static TierModels models(List<String> small, List<String> large, List<String> advice) {
        return new TierModels(
                Arrays.stream(AiTask.values()).collect(Collectors.toMap(Function.identity(), task -> switch (task) {
                    case CARD_CHECK, HARD_RULES, REJECTION_CHECK, TRANSLATION -> small;
                    case RATING, COMPANY_BRIEFS -> large;
                    case CV_REVIEW, CV_FIT -> advice;
                })));
    }
}
