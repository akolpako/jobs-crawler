package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;

/**
 * The translations of the vacancies a rating batch rated, one call each, saved as the agent saves
 * them. A vacancy the rating rejected, or one with a translation in any language, is not translated. A translation the
 * server does not take is noted in the run and not asked for again.
 */
final class BuiltInTranslations {

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final @Nullable ModelTarget target;
    private final AtomicBoolean outOfMoney = new AtomicBoolean();

    /** @param target {@code null} when no text is to be translated: then no call is made */
    BuiltInTranslations(RunMeter meter, BuiltInSteps steps, @Nullable ModelTarget target) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
    }

    /**
     * Translates the rated vacancies among {@code accepted}, while the run may make another call and the money left
     * pays for the estimate of one more.
     *
     * @param accepted the vacancies as the submission of the rating stored them
     * @throws ProviderException when the provider gave no answer for another reason than a text too large
     */
    void translate(List<Vacancy> accepted) {
        ModelTarget model = target;
        if (model == null) {
            return;
        }
        MainLanguage language = steps.language();
        int translated = 0;
        for (Vacancy vacancy : accepted) {
            String text = vacancy.text();
            if (vacancy.status() != VacancyStatus.NEW || vacancy.translation() != null || text == null) {
                continue;
            }
            if (meter.beforeCall().isPresent()) {
                break;
            }
            if (meter.affordable(model.ref(), CostProfile::translation, 1) == 0) {
                outOfMoney.set(true);
                break;
            }
            translated += translated(model, StageBatches.idOf(vacancy), text, language) ? 1 : 0;
        }
        int done = translated;
        if (done > 0) {
            meter.change(run -> run.counted(BuiltInCounters.translations(done)));
        }
    }

    /** Whether a translation was not started because the money left did not pay for its estimate. */
    boolean skippedForMoney() {
        return outOfMoney.get();
    }

    private boolean translated(ModelTarget model, String vacancyId, String text, MainLanguage language) {
        TranslationReply reply;
        try {
            reply = steps.model()
                    .translate(new TranslationCall(model, steps.guides().part(GuidePart.TRANSLATION), language, text));
        } catch (ProviderException e) {
            if (e.failure() != ProviderFailure.TOO_LARGE) {
                throw e;
            }
            noted(vacancyId, String.valueOf(e.getMessage()));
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
