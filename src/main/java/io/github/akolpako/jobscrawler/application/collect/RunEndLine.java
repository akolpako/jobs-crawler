package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/** The log line of a finished collection run of one source: what the run record holds, readable without Mongo. */
final class RunEndLine {

    private RunEndLine() {}

    static String of(Run run) {
        RunCounters counters = run.counters();
        long seconds = run.finishedAt()
                .map(end -> Duration.between(run.startedAt(), end).toSeconds())
                .orElse(0L);
        return ("Collect run %s of %s ended %s%s%s in %d s: found %d, new %d, title rejected %d, saved %d, "
                        + "fetched %d, merged %d, closed %d, requests %d; marks %s; errors %d")
                .formatted(
                        Objects.requireNonNullElse(run.id(), "unsaved"),
                        run.source(),
                        run.status().name().toLowerCase(Locale.ROOT),
                        run.dryRun() ? " (dry run)" : "",
                        run.marks().contains(RunMark.STOPPED) ? ", stopped by the user," : "",
                        seconds,
                        counters.found(),
                        counters.unseen(),
                        counters.titleRejected(),
                        counters.saved(),
                        counters.fetched(),
                        counters.merged(),
                        counters.closed(),
                        counters.requests(),
                        marks(run),
                        run.errors().size());
    }

    private static String marks(Run run) {
        if (run.marks().isEmpty()) {
            return "none";
        }
        return run.marks().stream()
                .sorted()
                .map(RunMark::name)
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(", "));
    }
}
