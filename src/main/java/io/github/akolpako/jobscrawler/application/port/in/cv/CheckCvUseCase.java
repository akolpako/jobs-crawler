package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import java.util.List;

/** The checks of the CV that need no model; they are computed on every read and never stored. */
public interface CheckCvUseCase {

    /** What a parser of an applicant tracking system reads of the CV. */
    List<CvFinding> findings(Cv cv);

    /** @throws UnknownVacancyException when no vacancy has this id */
    CvFit fit(String vacancyId);
}
