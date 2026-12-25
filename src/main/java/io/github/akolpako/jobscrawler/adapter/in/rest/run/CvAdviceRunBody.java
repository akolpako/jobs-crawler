package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelMode;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What only a call for CV advice has.
 *
 * @param vacancyId  only of the kind {@code vacancy}
 * @param cvId       the upload of the CV the call read
 * @param tier       the tier the model was chosen by; {@code null} when the user chose it by hand
 * @param model      the large model the call used; {@code null} until it chose one, and when it found none
 * @param effort     the level {@code model} worked at; {@code null} when it has none, and for older runs
 * @param usage      by model
 * @param costUsd    in dollars; {@code null} when the price of a model used is unknown
 * @param stopReason why the call ended; {@code null} while it goes
 */
record CvAdviceRunBody(
        @KeysOf(CvAdviceRun.Kind.class) String kind,
        @Nullable String vacancyId,
        String cvId,
        @KeysOf(ProviderKind.class) String provider,
        @KeysOf(ModelMode.class) String mode,
        @KeysOf(ModelTier.class) @Nullable String tier,
        @Nullable String model,
        @KeysOf(Effort.class) @Nullable String effort,
        boolean modelFallback,
        List<RunUsageBody> usage,
        @Nullable BigDecimal costUsd,
        @KeysOf(StopReason.class) @Nullable String stopReason) {

    static CvAdviceRunBody from(CvAdviceRun advice) {
        ModelTier tier = advice.tier();
        return new CvAdviceRunBody(
                ApiKeys.of(advice.kind()),
                advice.vacancyId(),
                advice.cvId(),
                ApiKeys.of(advice.provider()),
                ApiKeys.of(tier == null ? ModelMode.MANUAL : ModelMode.AUTO),
                ApiKeys.ofNullable(tier),
                advice.model(),
                ApiKeys.ofNullable(advice.effort()),
                advice.modelFallback(),
                advice.usage().stream().map(RunUsageBody::from).toList(),
                advice.costUsd(),
                ApiKeys.ofNullable(advice.stopReason()));
    }
}
