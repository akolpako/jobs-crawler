package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability.Blocker;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvAdviceRunningException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.CvReview;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Starts the calls for recommendations on the CV under the lock of their target and hands them to the executor, and
 * tells where they stand. A call left {@code running} while the lock of its target is free belonged to an instance
 * that stopped: it reads as interrupted, and the next start of the target closes it.
 */
public class CvAdviceService implements AdviseCvUseCase {

    /** The vacancies of Prepare, the only ones recommendations are written for. */
    static final Set<VacancyStatus> PREPARE =
            Set.of(VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);

    /** About what one call uses: the guide, a CV of two pages, the findings, and the answer. */
    static final TokenUsage ESTIMATE = new TokenUsage(10_000, 2_500, 0, 0, 0);

    private static final Logger log = LoggerFactory.getLogger(CvAdviceService.class);

    private final CvAdviceWiring wiring;
    private final CvAdviceLock lock;
    private final Executor executor;

    public CvAdviceService(
            CvAdviceParts parts, CvAdviceStores stores, CvAdviceJournal journal, CvAdviceLock lock, Executor executor) {
        this.wiring = new CvAdviceWiring(parts, stores, journal);
        this.lock = lock;
        this.executor = executor;
    }

    @Override
    public String startReview() {
        return start(null, RunTrigger.MANUAL);
    }

    @Override
    public void startAfterUpload() {
        Optional<Cv> cv = wiring.stores().records().find();
        if (cv.isEmpty() || !availability(cv.get()).canRun()) {
            return;
        }
        try {
            start(null, RunTrigger.UPLOAD);
        } catch (CvAdviceRunningException e) {
            log.info("CV advice goes already: {}", e.runIds());
        }
    }

    @Override
    public String startFit(String vacancyId) {
        Vacancy vacancy = vacancyOf(vacancyId);
        if (!PREPARE.contains(vacancy.status())) {
            throw new IllegalTransitionException(
                    CvRefusal.FIT_STATUS.with(vacancy.status().name().toLowerCase(Locale.ROOT)));
        }
        return start(vacancy, RunTrigger.MANUAL);
    }

    private String start(@Nullable Vacancy vacancy, RunTrigger trigger) {
        Cv cv = wiring.stores().records().find().orElseThrow(CvMissingException::new);
        ModelSettings settings = settings();
        ModelKey key = wiring.parts()
                .models()
                .keys()
                .find(settings.provider())
                .orElseThrow(() -> new InvalidValueException(
                        ModelRefusal.KEY_MISSING.with(settings.provider().display())));
        refuseBlocked(settings, cv);
        CvAdviceRun advice = CvAdviceRun.started(
                vacancy == null ? null : vacancy.id(), cv.cvId(), settings.provider(), settings.choice());
        String target = advice.target();
        CvAdviceLock.Held held = lock.tryAcquire(target)
                .orElseThrow(() -> new CvAdviceRunningException(wiring.journal().runningIds(target)));
        CvAdviceTask task;
        try {
            wiring.journal().closeInterrupted(target);
            Run stored = wiring.journal()
                    .insert(Run.startCvAdvice(advice, trigger, wiring.journal().now()));
            task = new CvAdviceTask(stored, new CallInput(cv, vacancy, key.key()), wiring, held);
        } catch (DuplicateRunException e) {
            held.release();
            throw new CvAdviceRunningException(wiring.journal().runningIds(target));
        } catch (RuntimeException e) {
            held.release();
            throw e;
        }
        launch(task);
        return task.runId();
    }

    private static void refuseBlocked(ModelSettings settings, Cv cv) {
        if (!settings.cvAdvice()) {
            throw new InvalidValueException(CvRefusal.ADVICE_OFF.with());
        }
        if (!cv.hasText()) {
            throw new InvalidValueException(CvRefusal.NO_TEXT.with());
        }
    }

    private void launch(CvAdviceTask task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException e) {
            task.abort(e);
        }
    }

    @Override
    public CvReviewView review(Cv cv) {
        CvReview review = cv.review();
        Instant at = review == null ? null : review.at();
        return new CvReviewView(
                progress(CvAdviceRun.GENERAL, cv.cvId(), at), review, review == null ? null : costOf(review.runId()));
    }

    @Override
    public Optional<CvFitView> fit(String vacancyId) {
        vacancyOf(vacancyId);
        Optional<Cv> cv = wiring.stores().records().find();
        if (cv.isEmpty()) {
            return Optional.empty();
        }
        String cvId = cv.get().cvId();
        CvFitAdvice fit = wiring.stores()
                .fits()
                .find(vacancyId)
                .filter(stored -> stored.cvId().equals(cvId))
                .orElse(null);
        Instant at = fit == null ? null : fit.at();
        return Optional.of(new CvFitView(progress(vacancyId, cvId, at), fit, fit == null ? null : costOf(fit.runId())));
    }

    /**
     * The latest call of the target on this upload: going while its lock is held, interrupted when not; failed when
     * it ended so after what is stored. A call ends by writing its end before it gives the lock back, so a run read
     * as going whose lock is free is read again: only one still going then lost its server.
     */
    private AdviceProgress progress(String target, String cvId, @Nullable Instant storedAt) {
        Optional<Run> latest = wiring.journal()
                .latest(target)
                .filter(run -> run.cvAdvice().orElseThrow().cvId().equals(cvId));
        if (latest.isEmpty()) {
            return new AdviceProgress.Idle();
        }
        Run run = latest.get();
        String runId = run.id();
        if (runId == null) {
            throw new IllegalStateException("A stored run has no id");
        }
        if (run.status() == RunStatus.RUNNING) {
            if (lock.held(target)) {
                return new AdviceProgress.Running(runId);
            }
            run = wiring.journal().find(runId).orElse(run);
            if (run.status() == RunStatus.RUNNING) {
                return new AdviceProgress.Failed(runId, StopReason.INTERRUPTED);
            }
        }
        Instant finished = run.finishedAt().orElseThrow();
        boolean failedLater = run.status() == RunStatus.FAILED && (storedAt == null || storedAt.isBefore(finished));
        return failedLater
                ? new AdviceProgress.Failed(
                        runId, run.cvAdvice().orElseThrow().findStopReason().orElseThrow())
                : new AdviceProgress.Idle();
    }

    private @Nullable BigDecimal costOf(@Nullable String runId) {
        return runId == null
                ? null
                : wiring.journal()
                        .find(runId)
                        .flatMap(Run::cvAdvice)
                        .map(CvAdviceRun::costUsd)
                        .orElse(null);
    }

    @Override
    public AdviceAvailability availability(@Nullable Cv cv) {
        ModelSettings settings = settings();
        BigDecimal estimate = estimate(settings);
        if (wiring.parts().models().keys().find(settings.provider()).isEmpty()) {
            return new AdviceAvailability(Blocker.KEY_MISSING, estimate);
        }
        if (!settings.cvAdvice()) {
            return new AdviceAvailability(Blocker.ADVICE_OFF, estimate);
        }
        if (cv == null || !cv.hasText()) {
            return new AdviceAvailability(Blocker.NO_TEXT, estimate);
        }
        return new AdviceAvailability(null, estimate);
    }

    /** The price of a usual call with the first large model of the tier advice uses, or the one chosen by hand. */
    private @Nullable BigDecimal estimate(ModelSettings settings) {
        Optional<ModelTable> table = wiring.parts().models().tables().table(settings.provider());
        if (table.isEmpty()) {
            return null;
        }
        ModelTable known = table.get();
        Optional<String> model = switch (settings.choice()) {
            case ModelChoice.Auto auto ->
                known.tier(CvAdviceTask.adviceTier(auto)).large().stream()
                        .filter(id -> known.find(id).isPresent())
                        .findFirst();
            case ModelChoice.Manual manual -> Optional.of(manual.largeModel());
        };
        return model.flatMap(known::find)
                .map(found -> known.costOf(found, ESTIMATE))
                .orElse(null);
    }

    private Vacancy vacancyOf(String vacancyId) {
        return wiring.stores()
                .vacancies()
                .findById(vacancyId)
                .orElseThrow(() -> new UnknownVacancyException(vacancyId));
    }

    private ModelSettings settings() {
        return wiring.parts().models().settings().find().orElse(ModelSettings.DEFAULT);
    }
}
