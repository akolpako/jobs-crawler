package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The translations of the vacancies a rating batch rated, one call each, saved as the agent saves
 * them. A vacancy the rating rejected, or one with a translation in any language, is not translated. A translation the
 * server does not take is noted in the run and not asked for again. Once the provider gives no answer to one, the
 * translation is off for the rest of the run, which goes on; every text left without one is counted.
 */
final class BuiltInTranslations {

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final @Nullable ModelTarget target;
    private final boolean wanted;
    private boolean off;
    private boolean stopped;
    private boolean outOfMoney;

    /**
     * @param target {@code null} when the task has no model it can work with, so that every text is skipped
     * @param wanted whether the user wants translations; without, no call is made and no text counted as skipped
     */
    BuiltInTranslations(RunMeter meter, BuiltInSteps steps, @Nullable ModelTarget target, boolean wanted) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.wanted = wanted;
    }

    /**
     * Translates the rated vacancies among {@code accepted}, while the run may make another call and the money left
     * pays for the estimate of one more.
     *
     * @param accepted the vacancies as the submission of the rating stored them
     */
    void translate(List<Vacancy> accepted) {
        List<Vacancy> needing =
                wanted ? accepted.stream().filter(BuiltInTranslations::needsOne).toList() : List.of();
        if (needing.isEmpty()) {
            return;
        }
        MainLanguage language = steps.language();
        int translated = 0;
        int skipped = 0;
        for (Vacancy vacancy : needing) {
            if (meter.beforeCall().isPresent()) {
                break;
            }
            if (!affordable()) {
                outOfMoney = true;
                break;
            }
            boolean done = translated(vacancy, language);
            translated += done ? 1 : 0;
            skipped += done || stopped ? 0 : 1;
        }
        BuiltInCounters counted = BuiltInCounters.translations(translated, skipped);
        meter.change(run -> run.counted(counted));
    }

    /** Whether a translation was not started because the money left did not pay for its estimate. */
    boolean skippedForMoney() {
        return outOfMoney;
    }

    private static boolean needsOne(Vacancy vacancy) {
        return vacancy.status() == VacancyStatus.NEW && vacancy.translation() == null && vacancy.text() != null;
    }

    /** Whether the money left pays for the next translation; one that makes no call costs nothing. */
    private boolean affordable() {
        ModelTarget model = target;
        return model == null || off || meter.affordable(model.ref(), CostProfile::translation, 1) > 0;
    }

    private boolean translated(Vacancy vacancy, MainLanguage language) {
        ModelTarget model = target;
        String text = vacancy.text();
        if (model == null || off || text == null) {
            return false;
        }
        String vacancyId = StageBatches.idOf(vacancy);
        TranslationReply reply;
        try {
            reply = steps.model()
                    .translate(new TranslationCall(model, steps.guides().part(GuidePart.TRANSLATION), language, text));
        } catch (ProviderException e) {
            failed(vacancyId, e);
            return false;
        }
        meter.used(model, reply.usage());
        return switch (reply) {
            case TranslationReply.Translated given -> saved(vacancyId, given, language);
            case TranslationReply.NotTranslated notTranslated -> {
                noted(vacancyId, notTranslated.problem());
                yield false;
            }
        };
    }

    private void failed(String vacancyId, ProviderException e) {
        String problem = String.valueOf(e.getMessage());
        switch (e.failure()) {
            case CANCELLED -> stopped = true;
            case TOO_LARGE -> noted(vacancyId, problem);
            case KEY_REJECTED, BILLING, MODEL_UNAVAILABLE, REJECTED_REQUEST, RATE_LIMITED, UNAVAILABLE -> {
                off = true;
                meter.change(run -> run.addError(TaskFailure.off(AiTask.TRANSLATION, problem)));
            }
        }
    }

    private boolean saved(String vacancyId, TranslationReply.Translated given, MainLanguage language) {
        try {
            steps.translations().translate(vacancyId, given.sourceLanguage(), language.key(), given.text());
            return true;
        } catch (InvalidValueException | IllegalTransitionException | UnknownVacancyException e) {
            noted(vacancyId, String.valueOf(e.getMessage()));
            return false;
        }
    }

    private void noted(String vacancyId, String problem) {
        meter.change(run -> run.addError("No translation of " + vacancyId + ": " + problem));
    }
}
