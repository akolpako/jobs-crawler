package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Recommendations on the CV by the model of the AI settings: general ones and ones for a vacancy. A call goes in the
 * background, one per target on all instances.
 */
public interface AdviseCvUseCase {

    /**
     * Starts the general recommendations on the CV, replacing the stored ones once done.
     *
     * @return the id of the run of the call
     * @throws CvMissingException         when no CV is uploaded
     * @throws InvalidValueException      when no key is saved, CV advice is off or the CV has no text
     * @throws IllegalTransitionException when Prepare is left to the agent
     * @throws CvAdviceRunningException   when a call for them goes already
     */
    String startReview();

    /**
     * Starts the general recommendations on a new upload when a call is possible; does nothing when not, or when a
     * call for them goes already.
     */
    void startAfterUpload();

    /**
     * Starts the recommendations for a vacancy of Prepare.
     *
     * @return the id of the run of the call
     * @throws UnknownVacancyException     when no vacancy has this id
     * @throws CvMissingException          when no CV is uploaded
     * @throws InvalidValueException       when no key is saved, CV advice is off or the CV has no text
     * @throws IllegalTransitionException  when Prepare is left to the agent, or the vacancy is not in Prepare
     * @throws CvAdviceRunningException    when a call for it goes already
     */
    String startFit(String vacancyId);

    /** The CV with its general recommendations and where their call stands; empty while no CV is uploaded. */
    Optional<ReviewedCv> reviewed();

    /**
     * The recommendations for a vacancy on the CV as it is; empty while no CV is uploaded.
     *
     * @throws UnknownVacancyException when no vacancy has this id
     */
    Optional<CvFitView> fit(String vacancyId);

    /** Whether a call is possible now; a {@code null} CV, none uploaded, reads as no text. */
    AdviceAvailability availability(AiTask task, @Nullable Cv cv);
}
