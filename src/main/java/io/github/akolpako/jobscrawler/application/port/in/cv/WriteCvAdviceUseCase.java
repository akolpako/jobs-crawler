package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;

/**
 * Recommendations on the CV the agent writes itself, checked as those of the server's own call. A refused answer is
 * not stored at all: the agent corrects it and submits again.
 */
public interface WriteCvAdviceUseCase {

    /** What the guide of these recommendations tells a model, the same text the server's own call reads. */
    String guide(CvGuideKind kind);

    /** The user's main language, in which the agent writes the problems and suggestions it submits. */
    MainLanguage mainLanguage();

    /**
     * Stores the general recommendations on the CV in place of any earlier.
     *
     * @param model the model the agent runs on
     * @return the recommendations as stored
     * @throws CvMissingException    when no CV is uploaded
     * @throws InvalidValueException when the CV has no text, the model is blank or too long, or an item fails a check
     */
    CvReview submitReview(String model, List<CvRecommendation> recommendations);

    /**
     * Stores the keywords and recommendations for a vacancy of Prepare in place of any earlier.
     *
     * @param model the model the agent runs on
     * @return them as stored
     * @throws UnknownVacancyException     when no vacancy has this id
     * @throws CvMissingException          when no CV is uploaded
     * @throws IllegalTransitionException  when the vacancy is not in Prepare
     * @throws InvalidValueException       when the CV has no text, the model is blank or too long, or an item fails a
     *                                     check
     */
    CvFitAdvice submitFit(
            String vacancyId, String model, List<FitKeyword> keywords, List<FitRecommendation> recommendations);
}
