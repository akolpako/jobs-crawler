package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * One start of the collector with the runs of its sources, as the Collect screen shows it in one row.
 *
 * @param launchId   shared by the runs; the run's id for a run stored before launches existed
 * @param status     {@code running} while a run is, else {@code failed} when a run failed, else {@code ok}
 * @param stopRequested the user asked the launch to stop and every run still {@code running} knows it; {@code false} once
 *                   it ended. While a run does not know it, the stop can be asked for again
 * @param dryRun     whether the start saved nothing
 * @param finishedAt when the last run ended; {@code null} while one is running
 * @param runs       ordered by source
 */
record LaunchResponse(
        String launchId,
        @KeysOf(RunTrigger.class) String trigger,
        @KeysOf(RunStatus.class) String status,
        boolean stopRequested,
        boolean dryRun,
        Instant startedAt,
        @Nullable Instant finishedAt,
        List<RunResponse> runs) {

    static LaunchResponse from(List<Run> runs) {
        Run first = runs.getFirst();
        String launchId = first.launchId();
        RunTrigger trigger = first.trigger();
        boolean running = runs.stream().anyMatch(Run::isRunning);
        RunStatus status = running
                ? RunStatus.RUNNING
                : runs.stream().anyMatch(run -> run.status() == RunStatus.FAILED) ? RunStatus.FAILED : RunStatus.OK;
        return new LaunchResponse(
                launchId == null ? Objects.requireNonNull(first.id(), "stored run has no id") : launchId,
                ApiKeys.of(trigger == null ? RunTrigger.MANUAL : trigger),
                ApiKeys.of(status),
                running && runs.stream().filter(Run::isRunning).allMatch(Run::stopRequested),
                first.dryRun(),
                runs.stream().map(Run::startedAt).min(Comparator.naturalOrder()).orElseThrow(),
                running
                        ? null
                        : runs.stream()
                                .map(Run::finishedAt)
                                .flatMap(Optional::stream)
                                .max(Comparator.naturalOrder())
                                .orElse(null),
                runs.stream().map(RunResponse::from).toList());
    }
}
