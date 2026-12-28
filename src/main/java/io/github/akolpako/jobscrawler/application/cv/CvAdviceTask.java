package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One call for recommendations in the background. It asks the provider for the models of the key again and takes the
 * model the AI settings give its task; it holds the lock of its target until it ends.
 */
final class CvAdviceTask implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(CvAdviceTask.class);

    private final String runId;
    private final AiSettings settings;
    private final Cv cv;
    private final @Nullable Vacancy vacancy;
    private final ProviderAccess access;
    private final CvAdviceWiring wiring;
    private final CvAdviceLock.Held held;

    CvAdviceTask(Run run, AiSettings settings, CallInput input, CvAdviceWiring wiring, CvAdviceLock.Held held) {
        this.runId = Objects.requireNonNull(run.id(), "stored run has no id");
        this.settings = settings;
        this.cv = input.cv();
        this.vacancy = input.vacancy();
        this.access = input.access();
        this.wiring = wiring;
        this.held = held;
    }

    String runId() {
        return runId;
    }

    @Override
    public void run() {
        try {
            wiring.journal().end(runId, advise(), null);
        } catch (ProviderException e) {
            wiring.journal().end(runId, reasonOf(e.failure()), e.getMessage());
        } catch (RuntimeException e) {
            log.error("CV advice run {} failed", runId, e);
            wiring.journal().end(runId, StopReason.FAULT, "Fault of the server: " + e);
        } finally {
            held.release();
        }
    }

    /** Ends the call when the executor did not take it. */
    void abort(RuntimeException cause) {
        try {
            wiring.journal().end(runId, StopReason.FAULT, "The executor did not take the call: " + cause);
        } finally {
            held.release();
        }
    }

    private StopReason advise() {
        ModelAccess models = wiring.parts().models();
        AiTask task = vacancy == null ? AiTask.CV_REVIEW : AiTask.CV_FIT;
        ProviderKind provider = settings.choice(task).provider().orElseThrow();
        ModelLists lists = ModelLists.of(provider, models.checks().refreshModels(provider, access), true);
        return switch (models.tasks().resolve(task, settings, lists)) {
            case TaskModel.Blocked blocked -> {
                wiring.journal().change(runId, run -> run.addError(blocked.detail()));
                yield StopReason.MODEL_UNAVAILABLE;
            }
            case TaskModel.Off off -> throw new IllegalStateException("The task " + off.task() + " is off");
            case TaskModel.Ready ready -> advise(models, ready);
        };
    }

    private StopReason advise(ModelAccess models, TaskModel.Ready ready) {
        ModelRef model = ready.model();
        wiring.journal()
                .change(runId, run -> run.chooseModel(model.model(), ready.effort(), ready.insteadOf() != null));
        AdviceCall call = new AdviceCall(
                runId,
                cv,
                models.tasks().target(ready, access, () -> false),
                wiring.stores().language(),
                new RunMeter(runId, wiring.journal(), null, models.tables()));
        Vacancy target = vacancy;
        return target == null
                ? new ReviewConversation(wiring.parts(), wiring.stores(), wiring.journal()).run(call)
                : new FitConversation(wiring.parts(), wiring.stores(), wiring.journal()).run(call, target);
    }

    /** A request too large or cut short after its retry is a fault here: a call has no vacancy to give up on. */
    private static StopReason reasonOf(ProviderFailure failure) {
        return switch (failure) {
            case KEY_REJECTED -> StopReason.KEY_REJECTED;
            case BILLING -> StopReason.BILLING;
            case MODEL_UNAVAILABLE -> StopReason.MODEL_UNAVAILABLE;
            case REJECTED_REQUEST, WEB_SEARCH_UNAVAILABLE -> StopReason.REJECTED_REQUEST;
            case TOO_LARGE, CANCELLED -> StopReason.FAULT;
            case RATE_LIMITED -> StopReason.RATE_LIMITED;
            case UNAVAILABLE -> StopReason.UNAVAILABLE;
        };
    }
}
