package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.AnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The attempts one run has sent to its source, in the order sent, and the one it sends next. Every attempt goes through
 * {@link #send}, so each is recorded once, whatever came of it. One per run, used by the run's thread only.
 */
final class RequestLog implements AnswerLog {

    private static final int FIRST_ERROR_STATUS = 400;

    private final Clock clock;
    private final List<SourceRequest> requests = new ArrayList<>();
    private @Nullable NextAttempt next;
    private @Nullable Answered answered;
    private boolean checkShown;
    private int throttled;
    private int repeatsPassed;

    RequestLog(Clock clock) {
        this.clock = clock;
    }

    /** Names the attempt the run sends once {@code wait} is over. */
    void plan(SiteRequest<?> request, int attempt, WaitReason reason, Duration wait) {
        next = new NextAttempt(
                reason,
                clock.instant().plus(wait),
                wait,
                request.endpoint(),
                request.target(),
                request.search(),
                attempt);
    }

    /** Sends one attempt and records it with what came back, an exception of the source included. */
    <T> T send(SiteRequest<T> request, int attempt) {
        answered = null;
        if (attempt == 1) {
            checkShown = false;
        }
        Instant sentAt = clock.instant();
        T value;
        try {
            value = request.send().get();
        } catch (RuntimeException e) {
            add(request, attempt, sentAt, outcomeOf(e), null);
            countCheck(e);
            throw e;
        }
        if (checkShown) {
            repeatsPassed++;
        }
        RequestOutcome outcome = outcomeOf(request, value);
        Integer found =
                outcome == RequestOutcome.OK ? request.found().apply(value).orElse(null) : null;
        add(request, attempt, sentAt, outcome, found);
        return value;
    }

    @Override
    public void answered(SiteAnswer answer) {
        answered = new Answered(answer, clock.instant());
    }

    List<SourceRequest> requests() {
        return List.copyOf(requests);
    }

    /** {@code null} before the first attempt and once the last planned one has ended. */
    @Nullable
    NextAttempt next() {
        return next;
    }

    /** Attempts sent so far, repeats included. */
    int count() {
        return requests.size();
    }

    /** Requests the site answered with its check, each counted once. */
    int throttled() {
        return throttled;
    }

    /** Requests that got their answer after the site's check. */
    int repeatsPassed() {
        return repeatsPassed;
    }

    private void countCheck(RuntimeException e) {
        if (e instanceof SourceThrottledException && !checkShown) {
            checkShown = true;
            throttled++;
        }
    }

    private void add(
            SiteRequest<?> request, int attempt, Instant sentAt, RequestOutcome outcome, @Nullable Integer found) {
        Answered got = answered;
        SiteAnswer answer = got == null ? null : got.answer();
        Instant endedAt = got == null ? clock.instant() : got.at();
        requests.add(new SourceRequest(
                requests.size() + 1,
                request.endpoint(),
                request.target(),
                attempt,
                sentAt,
                Math.max(0, Duration.between(sentAt, endedAt).toMillis()),
                answer == null ? null : answer.status(),
                outcome,
                answer == null ? null : answer.fabric(),
                answer == null ? null : answer.pop(),
                answer == null ? null : answer.retryAfter(),
                answer == null ? List.of() : answer.setCookieNames(),
                request.search(),
                found));
        next = null;
    }

    /** An error status the source took for an answer, such as one that only ends the paging, stays an error. */
    private <T> RequestOutcome outcomeOf(SiteRequest<T> request, T value) {
        if (request.gone().test(value)) {
            return RequestOutcome.GONE;
        }
        Answered got = answered;
        return got != null && got.answer().status() >= FIRST_ERROR_STATUS ? RequestOutcome.ERROR : RequestOutcome.OK;
    }

    private static RequestOutcome outcomeOf(RuntimeException e) {
        return switch (e) {
            case SourceThrottledException throttled -> RequestOutcome.THROTTLED;
            case SourceBlockedException blocked -> RequestOutcome.BLOCKED;
            case SourceUnavailableException unavailable -> RequestOutcome.UNAVAILABLE;
            case VacancyNotFoundException gone -> RequestOutcome.GONE;
            default -> RequestOutcome.ERROR;
        };
    }

    /** The answer to the attempt being sent and when it was read. */
    private record Answered(SiteAnswer answer, Instant at) {}
}
