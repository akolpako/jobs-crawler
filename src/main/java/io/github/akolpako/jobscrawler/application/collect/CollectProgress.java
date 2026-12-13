package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The record of one collection run of one source and its counters. The record is written with its version: a
 * refused write means another instance holding the collect lock has closed the run as interrupted, and this one
 * stops without writing anything more.
 *
 * <p>A run that ends without sending a single request gets the mark {@code skipped}, whatever its status: it does
 * not hold off the next run.
 */
final class CollectProgress {

    private static final Logger log = LoggerFactory.getLogger(CollectProgress.class);

    private final RunRepository runs;
    private final PoliteCaller caller;
    private final VacancySource source;
    private final Clock clock;
    private Run run;
    private int found;
    private int unseen;
    private int titleRejected;
    private int saved;
    private int fetched;
    private int closed;
    private int merged;
    private @Nullable Integer searchPage;

    /** @param source the session of the run, whose journal of requests goes into the record */
    CollectProgress(Run run, RunRepository runs, PoliteCaller caller, VacancySource source, Clock clock) {
        this.run = run;
        this.runs = runs;
        this.caller = caller;
        this.source = source;
        this.clock = clock;
    }

    String runId() {
        return Objects.requireNonNull(run.id(), "run is not saved");
    }

    boolean dryRun() {
        return run.dryRun();
    }

    @Nullable
    String launchId() {
        return run.launchId();
    }

    Instant startedAt() {
        return run.startedAt();
    }

    void mark(RunMark mark) {
        run.mark(mark);
    }

    /**
     * Marks the run blocked with the site's {@code Retry-After} and what is known of the refusing answer (the last
     * request sent), and records the answer as an error.
     */
    void blocked(SourceBlockedException e) {
        run.blocked(e.retryAfter(), refusal(e.headers()));
        addError(e);
    }

    /** Marks the run throttled with what is known of the last refusing answer, and records it as an error. */
    void throttled(SourceThrottledException e) {
        run.throttled(refusal(e.headers()));
        addError(e);
    }

    /** The refusing answer as the last request sent. */
    private RunRefusal refusal(List<String> headers) {
        long seconds = Duration.between(run.startedAt(), clock.instant()).toSeconds();
        return new RunRefusal(Math.max(1, caller.requests()), Math.max(0, seconds), headers, searchPage);
    }

    /**
     * Names the search page the requests from now on ask for, counted from 1, until {@link #searched()}: a refusal
     * in between carries it.
     */
    void searching(int page) {
        searchPage = page;
    }

    void searched() {
        searchPage = null;
    }

    void addError(String error) {
        run.addError(error);
    }

    void addError(RuntimeException e) {
        run.addError(describe(e));
    }

    void found(int cards) {
        found += cards;
    }

    void unseen() {
        unseen++;
    }

    void titleRejected() {
        titleRejected++;
    }

    void saved() {
        saved++;
    }

    void fetched() {
        fetched++;
    }

    void closed() {
        closed++;
    }

    void merged() {
        merged++;
    }

    /** Writes the counters so far. */
    void progress() {
        run.count(counters());
        run.recordRequests(source.journal());
        store();
    }

    void succeed() {
        end();
        run.succeed(clock.instant());
        store();
        log.info(RunEndLine.of(run));
    }

    void fail(String reason) {
        end();
        run.fail(reason, clock.instant());
        store();
        log.info(RunEndLine.of(run));
    }

    void fail(RuntimeException e) {
        fail(describe(e));
    }

    private void end() {
        run.count(counters());
        run.recordRequests(source.journal());
        if (caller.requests() == 0) {
            run.mark(RunMark.SKIPPED);
        }
        if (caller.throttled() > 0) {
            log.info(
                    "Collect run {} of {}: the site showed its check on {} first attempts, {} repeats passed",
                    run.id(),
                    run.source(),
                    caller.throttled(),
                    caller.repeatsPassed());
        }
    }

    private void store() {
        try {
            run = runs.update(run);
        } catch (ConcurrentUpdateException e) {
            throw new LostCollectRun(e);
        }
    }

    private RunCounters counters() {
        return new RunCounters(found, unseen, titleRejected, saved, fetched, caller.requests(), closed, merged, 0, 0);
    }

    /** Source errors carry the request in their message; anything else is a bug and keeps its class name. */
    private static String describe(RuntimeException e) {
        String message = e.getMessage();
        if (e instanceof SourceException && message != null && !message.isBlank()) {
            return message;
        }
        return e.toString();
    }
}
