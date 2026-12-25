package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.RequestSearch;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The record of one collection run of one source: its counters, its requests and the attempt it waits for. The record
 * is written with its version: a refused write means another instance holding the collect lock has closed the run as
 * interrupted, and this one stops without writing or sending anything more. The one other change of a running record is
 * the user's request to stop: a write takes it over and goes through.
 *
 * <p>A run that ends without sending a single request gets the mark {@code skipped}, whatever its status: it does
 * not hold off the next run.
 */
final class CollectProgress {

    private static final Logger log = LoggerFactory.getLogger(CollectProgress.class);

    private final RunRepository runs;
    private final RequestLog requests;
    private final Clock clock;
    private Run run;
    private int found;
    private int unseen;
    private int titleRejected;
    private int saved;
    private int fetched;
    private int closed;
    private int merged;
    private boolean stopAsked;

    /** @param requests the attempts of the run, which go into the record with every write */
    CollectProgress(Run run, RunRepository runs, RequestLog requests, Clock clock) {
        this.run = run;
        this.runs = runs;
        this.requests = requests;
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

    /**
     * Writes the attempts finished so far, the counters and the attempt that follows after {@code wait}.
     *
     * @throws LostCollectRun             when another instance closed the run: the attempt must not be sent
     * @throws CollectionStoppedException when the write found that the user asked the collection to stop
     */
    void await(SiteRequest<?> request, int attempt, WaitReason reason, Duration wait) {
        requests.plan(request, attempt, reason, wait);
        progress();
        if (stopAsked) {
            throw new CollectionStoppedException();
        }
    }

    /**
     * Looks up whether the user asked the collection to stop.
     *
     * @throws CollectionStoppedException when the user did
     */
    void requireNotStopped() {
        if (!stopAsked && runs.isStopRequested(runId())) {
            run.requestStop();
            stopAsked = true;
        }
        if (stopAsked) {
            throw new CollectionStoppedException();
        }
    }

    /** Whether this record has seen the user's request to stop, however the run ended. */
    boolean stopAsked() {
        return stopAsked;
    }

    /** Sends one attempt and records what came back; the next write stores it. */
    <T> T send(SiteRequest<T> request, int attempt) {
        return requests.send(request, attempt);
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
        RequestSearch search = requests.requests().getLast().search();
        return new RunRefusal(requests.count(), Math.max(0, seconds), headers, search == null ? null : search.page());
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

    /** Starts the card check of the run; the calls below record it, and the next write stores it. */
    void startCardCheck() {
        run.startCardCheck();
    }

    void cardModel(ModelRef model, @Nullable Effort effort) {
        run.chooseCardModel(model, effort);
    }

    void cardUsed(ModelRef model, TokenUsage tokens, @Nullable BigDecimal costUsd) {
        run.used(model, tokens, costUsd);
    }

    void cardCounts(CardCheckCounters more) {
        run.cardChecked(more);
    }

    void cardEnded(CardCheckOutcome outcome) {
        run.endCardCheck(outcome);
    }

    /** Writes the counters and the requests so far. */
    void progress() {
        run.count(counters());
        run.recordRequests(requests.requests());
        run.planNext(requests.next());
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
        run.recordRequests(requests.requests());
        if (requests.count() == 0) {
            run.mark(RunMark.SKIPPED);
        }
        if (requests.throttled() > 0) {
            log.info(
                    "Collect run {} of {}: the site showed its check on {} first attempts, {} repeats passed",
                    run.id(),
                    run.source(),
                    requests.throttled(),
                    requests.repeatsPassed());
        }
    }

    private void store() {
        try {
            run = runs.update(run);
        } catch (ConcurrentUpdateException e) {
            storeStopped(e);
        }
    }

    /** Writes the run again over the user's request to stop, when that is what the write met. */
    private void storeStopped(ConcurrentUpdateException conflict) {
        Run stored = runs.findById(runId())
                .filter(Run::isRunning)
                .filter(Run::stopRequested)
                .orElseThrow(() -> new LostCollectRun(conflict));
        stopAsked = true;
        run.takeOverStop(stored);
        try {
            run = runs.update(run);
        } catch (ConcurrentUpdateException e) {
            throw new LostCollectRun(e);
        }
    }

    private RunCounters counters() {
        return new RunCounters(
                found, unseen, titleRejected, saved, fetched, requests.count(), closed, merged, 0, 0, null);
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
