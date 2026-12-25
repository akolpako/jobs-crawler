package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * What only a call of the model for recommendations on the CV has: which CV and target it was for, the model it
 * used, what that cost and why it ended.
 *
 * @param vacancyId     exactly for {@link Kind#VACANCY}
 * @param tier          the tier every task was on at the start; {@code null} when the user chose for some of them
 * @param model         {@code null} until the call chose it, and when it found none
 * @param effort        {@code null} without a model, when the server knows no levels of it, and in records written
 *                      before runs kept it
 * @param modelFallback whether the tier gave another model than the first of its list
 * @param usage         by model, in the order of first use
 * @param stopReason    {@code null} while the call goes
 */
public record CvAdviceRun(
        Kind kind,
        @Nullable String vacancyId,
        String cvId,
        ProviderKind provider,
        @Nullable ModelTier tier,
        @Nullable String model,
        @Nullable Effort effort,
        boolean modelFallback,
        List<ModelUsage> usage,
        @Nullable StopReason stopReason) {

    /** The source of a run of general recommendations; a run for a vacancy has the vacancy's id. */
    public static final String GENERAL = "general";

    public enum Kind {
        GENERAL,
        VACANCY
    }

    public CvAdviceRun {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(cvId, "cvId");
        Objects.requireNonNull(provider, "provider");
        usage = List.copyOf(usage);
        if ((kind == Kind.VACANCY) != (vacancyId != null)) {
            throw new IllegalArgumentException(
                    "A call of kind " + kind + (vacancyId == null ? " lacks" : " has") + " a vacancy");
        }
    }

    public static CvAdviceRun started(
            @Nullable String vacancyId, String cvId, ProviderKind provider, @Nullable ModelTier tier) {
        return new CvAdviceRun(
                vacancyId == null ? Kind.GENERAL : Kind.VACANCY,
                vacancyId,
                cvId,
                provider,
                tier,
                null,
                null,
                false,
                List.of(),
                null);
    }

    /** The source of its run: {@value #GENERAL} or the vacancy. */
    public String target() {
        String vacancy = vacancyId;
        return vacancy == null ? GENERAL : vacancy;
    }

    /** The cost of every call together; {@code null} when the price of a model used is unknown. */
    public @Nullable BigDecimal costUsd() {
        return ModelUsage.totalCostUsd(usage);
    }

    public Optional<StopReason> findStopReason() {
        return Optional.ofNullable(stopReason);
    }

    /** @throws IllegalStateException when the model is chosen already */
    CvAdviceRun withModel(String chosen, @Nullable Effort level, boolean fallback) {
        if (model != null) {
            throw new IllegalStateException("The model of a call is chosen once");
        }
        return new CvAdviceRun(
                kind,
                vacancyId,
                cvId,
                provider,
                tier,
                Objects.requireNonNull(chosen),
                level,
                fallback,
                usage,
                stopReason);
    }

    CvAdviceRun used(ModelRef used, TokenUsage tokens, @Nullable BigDecimal cost) {
        List<ModelUsage> changed = ModelUsage.add(usage, used, tokens, cost);
        return new CvAdviceRun(
                kind, vacancyId, cvId, provider, tier, model, effort, modelFallback, changed, stopReason);
    }

    CvAdviceRun ended(StopReason reason) {
        return new CvAdviceRun(kind, vacancyId, cvId, provider, tier, model, effort, modelFallback, usage, reason);
    }
}
