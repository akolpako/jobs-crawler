package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * What only a call of the model for recommendations on the CV has: which CV and target it was for, the model it
 * used, what that cost and why it ended.
 *
 * @param vacancyId     exactly for {@link Kind#VACANCY}
 * @param choice        the choice of the AI settings at the start
 * @param model         the large model of the choice; {@code null} until the call chose it, and when it found none
 * @param modelFallback whether the tier gave another model than the first of its list
 * @param usage         by model, in the order of first use
 * @param stopReason    {@code null} while the call goes
 */
public record CvAdviceRun(
        Kind kind,
        @Nullable String vacancyId,
        String cvId,
        ProviderKind provider,
        ModelChoice choice,
        @Nullable String model,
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
        Objects.requireNonNull(choice, "choice");
        usage = List.copyOf(usage);
        if ((kind == Kind.VACANCY) != (vacancyId != null)) {
            throw new IllegalArgumentException(
                    "A call of kind " + kind + (vacancyId == null ? " lacks" : " has") + " a vacancy");
        }
    }

    public static CvAdviceRun started(
            @Nullable String vacancyId, String cvId, ProviderKind provider, ModelChoice choice) {
        return new CvAdviceRun(
                vacancyId == null ? Kind.GENERAL : Kind.VACANCY,
                vacancyId,
                cvId,
                provider,
                choice,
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
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (ModelUsage used : usage) {
            BigDecimal cost = used.costUsd();
            if (cost == null) {
                return null;
            }
            total = total.add(cost);
        }
        return total;
    }

    public Optional<StopReason> findStopReason() {
        return Optional.ofNullable(stopReason);
    }

    /** @throws IllegalStateException when the model is chosen already */
    CvAdviceRun withModel(String chosen, boolean fallback) {
        if (model != null) {
            throw new IllegalStateException("The model of a call is chosen once");
        }
        return new CvAdviceRun(
                kind, vacancyId, cvId, provider, choice, Objects.requireNonNull(chosen), fallback, usage, stopReason);
    }

    CvAdviceRun used(String used, TokenUsage tokens, @Nullable BigDecimal cost) {
        List<ModelUsage> changed = new ArrayList<>(usage);
        int index = -1;
        for (int i = 0; i < changed.size(); i++) {
            if (changed.get(i).model().equals(used)) {
                index = i;
            }
        }
        if (index < 0) {
            changed.add(new ModelUsage(used, tokens, cost));
        } else {
            changed.set(index, changed.get(index).plus(tokens, cost));
        }
        return new CvAdviceRun(kind, vacancyId, cvId, provider, choice, model, modelFallback, changed, stopReason);
    }

    CvAdviceRun ended(StopReason reason) {
        return new CvAdviceRun(kind, vacancyId, cvId, provider, choice, model, modelFallback, usage, reason);
    }
}
