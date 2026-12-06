package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelChooser;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One call for recommendations in the background. It asks the provider for the models of the key again and takes the
 * large model of the AI settings; it holds the lock of its target until it ends.
 */
final class CvAdviceTask implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(CvAdviceTask.class);

    /**
     * The tier whose large model gives advice when the settings choose models automatically: one above theirs, as
     * advice on a weaker model is not worth reading. A model chosen by hand still wins.
     */
    static ModelTier adviceTier(ModelChoice.Auto auto) {
        return auto.tier().stepUp();
    }

    private final String runId;
    private final CvAdviceRun advice;
    private final Cv cv;
    private final @Nullable Vacancy vacancy;
    private final ApiKey key;
    private final CvAdviceWiring wiring;
    private final CvAdviceLock.Held held;

    CvAdviceTask(Run run, CallInput input, CvAdviceWiring wiring, CvAdviceLock.Held held) {
        this.runId = Objects.requireNonNull(run.id(), "stored run has no id");
        this.advice = run.cvAdvice().orElseThrow();
        this.cv = input.cv();
        this.vacancy = input.vacancy();
        this.key = input.key();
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
        ProviderKind provider = advice.provider();
        Set<String> offered = models.keyModels().refreshModels(provider, key).stream()
                .map(OfferedModel::id)
                .collect(Collectors.toUnmodifiableSet());
        ModelTable table = models.tables().table(provider).orElse(null);
        Optional<RoleChoice> chosen = choose(table, offered);
        if (chosen.isEmpty()) {
            wiring.journal().change(runId, run -> run.addError(noModel()));
            return StopReason.MODEL_UNAVAILABLE;
        }
        RoleChoice large = chosen.get();
        wiring.journal().change(runId, run -> run.chooseModel(large.model(), large.fallback()));
        boolean forced = table == null
                || table.find(large.model()).map(KnownModel::forcedToolChoice).orElse(true);
        MainLanguage language = wiring.stores().language();
        AdviceCall call = new AdviceCall(
                runId,
                cv,
                new ModelTarget(provider, key, large.model(), forced),
                language,
                new RunMeter(runId, wiring.journal(), null, table));
        Vacancy target = vacancy;
        return target == null
                ? new ReviewConversation(wiring.parts(), wiring.stores(), wiring.journal()).run(call)
                : new FitConversation(wiring.parts(), wiring.stores(), wiring.journal()).run(call, target);
    }

    private Optional<RoleChoice> choose(@Nullable ModelTable table, Set<String> offered) {
        return switch (advice.choice()) {
            case ModelChoice.Auto auto ->
                Optional.ofNullable(table)
                        .map(known -> ModelChooser.choose(adviceTier(auto), known, offered))
                        .flatMap(tier -> Optional.ofNullable(tier.large()));
            case ModelChoice.Manual manual ->
                offered.contains(manual.largeModel())
                        ? Optional.of(new RoleChoice(manual.largeModel(), manual.largeModel()))
                        : Optional.empty();
        };
    }

    private String noModel() {
        return switch (advice.choice()) {
            case ModelChoice.Auto auto ->
                "No model of the tier " + adviceTier(auto).name().toLowerCase(Locale.ROOT)
                        + " is available to the key of " + advice.provider().display();
            case ModelChoice.Manual manual ->
                "Model " + manual.largeModel() + " is not available to the key of "
                        + advice.provider().display();
        };
    }

    /** A request too large or cut short after its retry is a fault here: a call has no vacancy to give up on. */
    private static StopReason reasonOf(ProviderFailure failure) {
        return switch (failure) {
            case KEY_REJECTED -> StopReason.KEY_REJECTED;
            case BILLING -> StopReason.BILLING;
            case MODEL_UNAVAILABLE -> StopReason.MODEL_UNAVAILABLE;
            case REJECTED_REQUEST -> StopReason.REJECTED_REQUEST;
            case TOO_LARGE, CANCELLED -> StopReason.FAULT;
            case RATE_LIMITED -> StopReason.RATE_LIMITED;
            case UNAVAILABLE -> StopReason.UNAVAILABLE;
        };
    }
}
