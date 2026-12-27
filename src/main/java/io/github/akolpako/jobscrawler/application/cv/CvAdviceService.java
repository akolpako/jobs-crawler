package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.TaskEstimates;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability.Blocker;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvAdviceRunningException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.application.port.in.cv.ReviewedCv;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatusName;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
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
        if (cv.isEmpty() || !availability(AiTask.CV_REVIEW, cv.get()).canRun()) {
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
            throw new IllegalTransitionException(CvRefusal.FIT_STATUS.with(VacancyStatusName.of(vacancy.status())));
        }
        return start(vacancy, RunTrigger.MANUAL);
    }

    private String start(@Nullable Vacancy vacancy, RunTrigger trigger) {
        Cv cv = wiring.stores().records().find().orElseThrow(CvMissingException::new);
        AiSettings settings = settings();
        AiTask advised = vacancy == null ? AiTask.CV_REVIEW : AiTask.CV_FIT;
        if (settings.prepare() == StageWorker.AGENT) {
            throw new IllegalTransitionException(CvRefusal.BY_AGENT.with());
        }
        ProviderKind provider = providerOf(settings, advised);
        ModelKey key = wiring.parts()
                .models()
                .keys()
                .find(provider)
                .orElseThrow(() -> new InvalidValueException(ModelRefusal.KEY_MISSING.with(provider.display())));
        refuseBlocked(settings, advised, cv);
        CvAdviceRun advice =
                CvAdviceRun.started(vacancy == null ? null : vacancy.id(), cv.cvId(), provider, settings.tier());
        String target = advice.target();
        CvAdviceLock.Held held = lock.tryAcquire(target)
                .orElseThrow(() -> new CvAdviceRunningException(wiring.journal().runningIds(target)));
        CvAdviceTask task;
        try {
            wiring.journal().closeInterrupted(target);
            Run stored = wiring.journal()
                    .insert(Run.startCvAdvice(advice, trigger, wiring.journal().now()));
            task = new CvAdviceTask(stored, settings, new CallInput(cv, vacancy, key.access()), wiring, held);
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

    private static void refuseBlocked(AiSettings settings, AiTask task, Cv cv) {
        if (settings.isOff(task)) {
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
    public Optional<ReviewedCv> reviewed() {
        Optional<Cv> upload = wiring.stores().records().find();
        if (upload.isEmpty()) {
            return Optional.empty();
        }
        String cvId = upload.get().cvId();
        LatestCall call = latestCall(CvAdviceRun.GENERAL, cvId);
        return wiring.stores().records().find().map(cv -> {
            LatestCall ofCv = cv.cvId().equals(cvId) ? call : latestCall(CvAdviceRun.GENERAL, cv.cvId());
            return new ReviewedCv(cv, reviewOf(cv, ofCv));
        });
    }

    private CvReviewView reviewOf(Cv cv, @Nullable LatestCall call) {
        CvReview review = cv.review();
        Instant at = review == null ? null : review.at();
        AdviceProgress progress = progress(call, at);
        String storedRunId = review == null ? null : review.runId();
        return new CvReviewView(progress, review, costOf(storedRunId), providerOfCall(progress, storedRunId));
    }

    @Override
    public Optional<CvFitView> fit(String vacancyId) {
        vacancyOf(vacancyId);
        Optional<Cv> cv = wiring.stores().records().find();
        if (cv.isEmpty()) {
            return Optional.empty();
        }
        String cvId = cv.get().cvId();
        LatestCall call = latestCall(vacancyId, cvId);
        CvFitAdvice fit = wiring.stores()
                .fits()
                .find(vacancyId)
                .filter(stored -> stored.cvId().equals(cvId))
                .orElse(null);
        Instant at = fit == null ? null : fit.at();
        AdviceProgress progress = progress(call, at);
        String storedRunId = fit == null ? null : fit.runId();
        return Optional.of(new CvFitView(progress, fit, costOf(storedRunId), providerOfCall(progress, storedRunId)));
    }

    /**
     * The latest call of the target on this upload, {@code null} when there is none, as it stands: a run read as going whose lock is free is read
     * again, because a call writes its end before it gives the lock back. Read before the advice it stored: a call
     * stores its advice before it ends, so a call read as ended has its advice in what is read next.
     */
    private @Nullable LatestCall latestCall(String target, String cvId) {
        Optional<Run> latest = wiring.journal()
                .latest(target)
                .filter(run -> run.cvAdvice().orElseThrow().cvId().equals(cvId));
        if (latest.isEmpty()) {
            return null;
        }
        Run run = latest.get();
        if (run.status() != RunStatus.RUNNING) {
            return new LatestCall(run, false);
        }
        if (lock.held(target)) {
            return new LatestCall(run, true);
        }
        return new LatestCall(wiring.journal().find(idOf(run)).orElse(run), false);
    }

    private record LatestCall(Run run, boolean lockHeld) {}

    /**
     * Going while the call runs with its lock held, interrupted when it runs without; failed when it ended so after
     * what is stored.
     */
    private AdviceProgress progress(@Nullable LatestCall call, @Nullable Instant storedAt) {
        if (call == null) {
            return new AdviceProgress.Idle();
        }
        Run run = call.run();
        String runId = idOf(run);
        if (run.status() == RunStatus.RUNNING) {
            return call.lockHeld()
                    ? new AdviceProgress.Running(runId)
                    : new AdviceProgress.Failed(runId, StopReason.INTERRUPTED);
        }
        Instant finished = run.finishedAt().orElseThrow();
        boolean failedLater = run.status() == RunStatus.FAILED && (storedAt == null || storedAt.isBefore(finished));
        return failedLater
                ? new AdviceProgress.Failed(
                        runId, run.cvAdvice().orElseThrow().findStopReason().orElseThrow())
                : new AdviceProgress.Idle();
    }

    private static String idOf(Run run) {
        String runId = run.id();
        if (runId == null) {
            throw new IllegalStateException("A stored run has no id");
        }
        return runId;
    }

    private @Nullable BigDecimal costOf(@Nullable String runId) {
        return adviceRun(runId).map(CvAdviceRun::costUsd).orElse(null);
    }

    private @Nullable ProviderKind providerOfCall(AdviceProgress progress, @Nullable String storedRunId) {
        String runId = switch (progress) {
            case AdviceProgress.Running running -> running.runId();
            case AdviceProgress.Failed failed -> failed.runId();
            case AdviceProgress.Idle _ -> storedRunId;
        };
        return adviceRun(runId).map(CvAdviceRun::provider).orElse(null);
    }

    private Optional<CvAdviceRun> adviceRun(@Nullable String runId) {
        return runId == null ? Optional.empty() : wiring.journal().find(runId).flatMap(Run::cvAdvice);
    }

    @Override
    public AdviceAvailability availability(AiTask task, @Nullable Cv cv) {
        AiSettings settings = settings();
        ProviderKind provider = providerOf(settings, task);
        Optional<ModelKey> key = wiring.parts().models().keys().find(provider);
        TaskModel given = given(settings, task, key.map(this::storedList).orElse(ModelLists.NOT_ASKED));
        return new AdviceAvailability(blockerOf(settings, task, cv, key.isPresent(), given), provider, estimate(given));
    }

    private static @Nullable Blocker blockerOf(
            AiSettings settings, AiTask task, @Nullable Cv cv, boolean keyStored, TaskModel given) {
        if (settings.prepare() == StageWorker.AGENT) {
            return Blocker.BY_AGENT;
        }
        // Nothing saved and no preset to work with: the user chose no model and switched nothing off.
        if (settings.equals(AiSettings.EMPTY)) {
            return Blocker.NO_MODEL;
        }
        if (!keyStored) {
            return Blocker.KEY_MISSING;
        }
        if (settings.isOff(task)) {
            return Blocker.ADVICE_OFF;
        }
        if (given instanceof TaskModel.Blocked) {
            return Blocker.NO_MODEL;
        }
        return cv == null || !cv.hasText() ? Blocker.NO_TEXT : null;
    }

    /**
     * The model the settings give advice; for advice that is off, the one they give the rating, so that its price can
     * be shown. A rating without a choice has none to give, and an optional task cannot take that over.
     */
    private TaskModel given(AiSettings settings, AiTask task, ModelLists lists) {
        TaskChoice rating = settings.choice(AiTask.RATING);
        boolean borrows = settings.isOff(task) && !(rating instanceof TaskChoice.Unset);
        AiSettings switchedOn = borrows ? settings.with(task, rating) : settings;
        return wiring.parts().models().tasks().resolve(task, switchedOn, lists);
    }

    /** The models of the key as stored; the provider is not asked, a call does that before it picks. */
    private ModelLists storedList(ModelKey key) {
        ProviderKind provider = key.provider();
        var offered = key.offered();
        return offered == null ? ModelLists.NOT_ASKED : ModelLists.of(provider, offered.models(), true);
    }

    /** The price of a usual call with the model. */
    private @Nullable BigDecimal estimate(TaskModel given) {
        ModelTables tables = wiring.parts().models().tables();
        return switch (given) {
            case TaskModel.Blocked _, TaskModel.Off _ -> null;
            case TaskModel.Ready ready ->
                tables.table(ready.model().provider())
                        .flatMap(table -> table.find(ready.model().model())
                                .map(found -> table.costOf(found, TaskEstimates.CV_CALL)))
                        .orElse(null);
        };
    }

    /**
     * The provider of the task; one without a model is asked about with the one of the rating, and without that one
     * with a provider there is a key of.
     */
    private ProviderKind providerOf(AiSettings settings, AiTask task) {
        return settings.choice(task)
                .provider()
                .or(() -> settings.choice(AiTask.RATING).provider())
                .orElseGet(this::providerWithKey);
    }

    private ProviderKind providerWithKey() {
        ProviderAccessRepository keys = wiring.parts().models().keys();
        return Arrays.stream(ProviderKind.values())
                .filter(provider -> keys.find(provider).isPresent())
                .findFirst()
                .orElse(TaskChoice.PRESET_PROVIDER);
    }

    private Vacancy vacancyOf(String vacancyId) {
        return wiring.stores()
                .vacancies()
                .findById(vacancyId)
                .orElseThrow(() -> new UnknownVacancyException(vacancyId));
    }

    private AiSettings settings() {
        return wiring.parts().models().current();
    }
}
