package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.run.FailedTaskBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.AgentQueue;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.BudgetSpent;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ClosedInPreparation;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.CvMissing;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.DuplicatesWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.EvaluationFailed;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.PlacesWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ProposalsWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.RunFailed;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.SourceBlocked;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.SourceEmpty;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Something to look at. {@code kind} says which fields are set: {@code source_blocked}, {@code source_empty} and
 * {@code budget_spent} have {@code source}, {@code name}, {@code runId}, {@code at}, and {@code source_blocked} also {@code blockedInARow}
 * and {@code coolingUntil}, when the cooldown after the blocks ends; {@code run_failed} has {@code runId},
 * {@code stage}, {@code source} (for {@code collect}), {@code error}, {@code at}; {@code closed_in_preparation}
 * has {@code vacancyId}, {@code company} (the name of its stored company, else the one the site gave), {@code role},
 * {@code at}; {@code agent_queue}, {@code duplicates_waiting}, {@code proposals_waiting} and {@code cv_missing}, vacancies to
 * apply to while no CV is uploaded, have {@code waiting}; {@code places_waiting} has
 * {@code unrecognisedPlaces} and {@code duplicatePlaces}; {@code evaluation_failed}, the latest run of the built-in
 * evaluation failed, has {@code runId}, {@code reason}, {@code error} and {@code at}, when it ended. Fields a kind does not have are {@code null}.
 */
record AttentionBody(
        @KeysOf(
                values = {
                    "source_blocked",
                    "source_empty",
                    "budget_spent",
                    "run_failed",
                    "closed_in_preparation",
                    "agent_queue",
                    "duplicates_waiting",
                    "proposals_waiting",
                    "places_waiting",
                    "evaluation_failed",
                    "cv_missing"
                })
        String kind,

        @Nullable String source,
        @Nullable String name,
        @Nullable String runId,
        @KeysOf(RunStage.class) @Nullable String stage,
        @Nullable String error,
        @Nullable String vacancyId,
        @Nullable String company,
        @Nullable String role,
        @Nullable Integer waiting,
        @Nullable Instant at,
        @Nullable Integer blockedInARow,
        @Nullable Instant coolingUntil,
        @Nullable Integer unrecognisedPlaces,
        @Nullable Integer duplicatePlaces,
        @KeysOf(StopReason.class) @Nullable String reason,
        @Nullable FailedTaskBody failedTask) {

    static AttentionBody from(Attention attention, ShownCompanies companies) {
        return switch (attention) {
            case SourceBlocked blocked ->
                new AttentionBody(
                        "source_blocked",
                        blocked.source(),
                        blocked.name(),
                        blocked.runId(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        blocked.at(),
                        blocked.inARow(),
                        blocked.coolingUntil(),
                        null,
                        null,
                        null,
                        null);
            case SourceEmpty empty ->
                new AttentionBody(
                        "source_empty",
                        empty.source(),
                        empty.name(),
                        empty.runId(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        empty.at(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case BudgetSpent spent ->
                new AttentionBody(
                        "budget_spent",
                        spent.source(),
                        spent.name(),
                        spent.runId(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        spent.at(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case RunFailed failed ->
                new AttentionBody(
                        "run_failed",
                        failed.source(),
                        null,
                        failed.runId(),
                        ApiKeys.of(failed.stage()),
                        failed.error(),
                        null,
                        null,
                        null,
                        null,
                        failed.at(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case ClosedInPreparation closed ->
                new AttentionBody(
                        "closed_in_preparation",
                        null,
                        null,
                        null,
                        null,
                        null,
                        closed.vacancyId(),
                        companies.nameOf(closed.companyId(), closed.company()),
                        closed.role(),
                        null,
                        closed.at(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case AgentQueue queue ->
                new AttentionBody(
                        "agent_queue",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        queue.waiting(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case DuplicatesWaiting duplicates ->
                new AttentionBody(
                        "duplicates_waiting",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        duplicates.pairs(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case ProposalsWaiting proposals ->
                new AttentionBody(
                        "proposals_waiting",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        proposals.proposals(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case EvaluationFailed failed ->
                new AttentionBody(
                        "evaluation_failed",
                        null,
                        null,
                        failed.runId(),
                        null,
                        failed.error(),
                        null,
                        null,
                        null,
                        null,
                        failed.at(),
                        null,
                        null,
                        null,
                        null,
                        ApiKeys.of(failed.reason()),
                        failed.failed() == null ? null : FailedTaskBody.from(failed.failed()));
            case CvMissing missing ->
                new AttentionBody(
                        "cv_missing",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        missing.waiting(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
            case PlacesWaiting places ->
                new AttentionBody(
                        "places_waiting",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        places.unrecognised(),
                        places.possibleDuplicates(),
                        null,
                        null);
        };
    }
}
