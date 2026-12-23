package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.config.source.SourceBadgeBody;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The five stages for the strip and the Digest, in pipeline order, and the list
 * of what needs the user's attention. Every stage has the common fields {@code key}, {@code running},
 * {@code problem}, {@code waitingForUser} and {@code waitingForAgent} ({@code null} at a stage the agent has no part
 * in), then its own numbers. {@code openVacancies} counts the vacancies still on their way to an application.
 * {@code funnel} places every vacancy ever stored: found, fully loaded, rated, shortlisted and applied, each step with
 * the branches that stopped there.
 */
public record PipelineResponse(
        CollectStageBody collect,
        EvaluateStageBody evaluate,
        ReviewStageBody review,
        PrepareStageBody prepare,
        AppliedStageBody applied,
        List<AttentionBody> attention,
        int openVacancies,
        List<FunnelStepBody> funnel) {

    /** @param companies the names of the companies of the vacancies the attention lists */
    public static PipelineResponse from(Pipeline pipeline, ShownCompanies companies) {
        Pipeline.Collect collect = pipeline.collect();
        Pipeline.Evaluate evaluate = pipeline.evaluate();
        Pipeline.ReviewStage review = pipeline.review();
        Pipeline.Prepare prepare = pipeline.prepare();
        Pipeline.Applied applied = pipeline.applied();
        return new PipelineResponse(
                new CollectStageBody(
                        collect.key(),
                        collect.running(),
                        collect.launchId(),
                        collect.stopping(),
                        collect.problem(),
                        collect.waitingForUser(),
                        collect.waitingForAgent(),
                        collect.sources().stream()
                                .map(source -> new CollectingSourceBody(source.source(), badge(source.badge())))
                                .toList(),
                        collect.waitingForText(),
                        collect.lastRunAt(),
                        collect.titleRejected(),
                        collect.companyBlocked(),
                        collect.merged()),
                new EvaluateStageBody(
                        evaluate.key(),
                        evaluate.running(),
                        evaluate.problem(),
                        evaluate.waitingForUser(),
                        evaluate.waitingForAgent(),
                        evaluate.waitingForFilter(),
                        evaluate.waitingForRating(),
                        evaluate.leased(),
                        evaluate.lastSubmittedAt(),
                        evaluate.filtered(),
                        evaluate.filteredByCriterion(),
                        evaluate.rated(),
                        evaluate.ratedByGroup(),
                        BuiltInStageBody.from(evaluate.builtIn())),
                new ReviewStageBody(
                        review.key(),
                        review.running(),
                        review.problem(),
                        review.waitingForUser(),
                        review.waitingForAgent(),
                        review.byGroup(),
                        review.watched(),
                        review.rejected(),
                        review.closed(),
                        review.duplicates()),
                new PrepareStageBody(
                        prepare.key(),
                        prepare.running(),
                        prepare.problem(),
                        prepare.waitingForUser(),
                        prepare.waitingForAgent(),
                        prepare.closed()),
                new AppliedStageBody(
                        applied.key(),
                        applied.running(),
                        applied.problem(),
                        applied.waitingForUser(),
                        applied.waitingForAgent(),
                        applied.total(),
                        applied.thisMonth()),
                pipeline.attention().stream()
                        .map(attention -> AttentionBody.from(attention, companies))
                        .toList(),
                pipeline.openVacancies(),
                pipeline.funnel().steps().stream().map(FunnelStepBody::from).toList());
    }

    private static @Nullable SourceBadgeBody badge(@Nullable SourceBadge badge) {
        return badge == null ? null : new SourceBadgeBody(badge.name(), badge.letter(), badge.color());
    }
}
