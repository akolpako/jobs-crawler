package io.github.akolpako.jobscrawler.domain.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What the server knows of the models of one provider: their prices, which of them each tier prefers, the models it
 * leaves out on purpose and the profile the cost of a tier is estimated on. It lies in the resources of the server and
 * changes by a commit when prices change or models come out.
 *
 * @param webSearchPer1000 dollars for a thousand web searches
 * @param ignored          ids the tiers leave out, with the reason: limited access, an expensive line
 */
public record ModelTable(
        ProviderKind provider,
        LocalDate pricesAsOf,
        URI pricesUrl,
        BigDecimal webSearchPer1000,
        List<KnownModel> models,
        Map<ModelTier, TierModels> tiers,
        Map<String, String> ignored,
        CostProfile profile) {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1_000);
    private static final int COST_SCALE = 4;

    public ModelTable {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(pricesAsOf, "pricesAsOf");
        Objects.requireNonNull(pricesUrl, "pricesUrl");
        Objects.requireNonNull(webSearchPer1000, "webSearchPer1000");
        Objects.requireNonNull(profile, "profile");
        models = List.copyOf(models);
        tiers = tiers.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(tiers));
        ignored = Map.copyOf(ignored);
    }

    public Optional<KnownModel> find(String id) {
        return models.stream().filter(model -> model.id().equals(id)).findFirst();
    }

    /** {@link #costOf} of a call of the model with this id; empty when the table has no price of it. */
    public Optional<BigDecimal> costOfCall(String model, TokenUsage used) {
        return find(model).map(known -> costOf(known, used));
    }

    /** The ids of one tier; empty lists for a tier the table does not fill. */
    public TierModels tier(ModelTier tier) {
        return tiers.getOrDefault(tier, new TierModels(List.of(), List.of()));
    }

    /**
     * What the steps of {@link #profile()} cost on {@code model}, without the cache: the tokens of the profile take in
     * thinking and the search results a brief reads.
     */
    public StepCosts costs(KnownModel model) {
        return new StepCosts(
                cost(model, profile.vacancies(), profile.filter()),
                cost(model, profile.translated(), profile.translation()),
                cost(model, profile.rated(), profile.rating()),
                cost(model, profile.briefs(), profile.brief()),
                cost(model, profile.laterBriefs(), profile.brief()));
    }

    /**
     * What one unit of a step is estimated to cost on the model with this id, as {@link #costs} counts it; empty when
     * the table has no price of it.
     */
    public Optional<BigDecimal> unitCost(String model, StepTokens step) {
        return find(model).map(known -> cost(known, 1, step));
    }

    /**
     * What one call cost: tokens of each kind at the price of the call's length of prompt, and the web searches. Not
     * rounded, so that the sum of many calls stays exact.
     */
    public BigDecimal costOf(KnownModel model, TokenUsage used) {
        TokenPrice price = model.priceFor(used.input() + used.cacheWrite() + used.cacheRead());
        BigDecimal tokens = price.input()
                .multiply(BigDecimal.valueOf(used.input()))
                .add(price.output().multiply(BigDecimal.valueOf(used.output())))
                .add(price.cacheWrite().multiply(BigDecimal.valueOf(used.cacheWrite())))
                .add(price.cacheRead().multiply(BigDecimal.valueOf(used.cacheRead())))
                .divide(MILLION, MathContext.DECIMAL64);
        return tokens.add(webSearchPer1000
                .multiply(BigDecimal.valueOf(used.webSearches()))
                .divide(THOUSAND, MathContext.DECIMAL64));
    }

    private BigDecimal cost(KnownModel model, int units, StepTokens step) {
        TokenPrice price = model.priceFor(step.input());
        BigDecimal tokens = price.input()
                .multiply(BigDecimal.valueOf(step.input()))
                .add(price.output().multiply(BigDecimal.valueOf(step.output())))
                .divide(MILLION, MathContext.DECIMAL64);
        BigDecimal searches =
                webSearchPer1000.multiply(BigDecimal.valueOf(step.searches())).divide(THOUSAND, MathContext.DECIMAL64);
        return tokens.add(searches).multiply(BigDecimal.valueOf(units)).setScale(COST_SCALE, RoundingMode.HALF_UP);
    }
}
