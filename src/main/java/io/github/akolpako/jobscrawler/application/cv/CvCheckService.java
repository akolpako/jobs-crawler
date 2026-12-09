package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvVacancy;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Optional;

/**
 * Runs the checks of the CV that need no model on the stored CV and, for a vacancy, on its text. The words of a
 * vacancy are those the model picked for it when its recommendations on this upload are stored, and otherwise the
 * words told by their shape.
 */
public class CvCheckService implements CheckCvUseCase {

    private final CvChecks checks;
    private final CvRepository records;
    private final VacancyRepository vacancies;
    private final CvFitRepository fits;

    public CvCheckService(CvChecks checks, CvRepository records, VacancyRepository vacancies, CvFitRepository fits) {
        this.checks = checks;
        this.records = records;
        this.vacancies = vacancies;
        this.fits = fits;
    }

    @Override
    public List<CvFinding> findings(Cv cv) {
        return checks.general(cv);
    }

    @Override
    public CvFit fit(String vacancyId) {
        Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
        Optional<Cv> found = records.find();
        if (found.isEmpty()) {
            return new CvFit(false, false, List.of());
        }
        Cv cv = found.get();
        Translation translation = vacancy.translation();
        CvVacancy read = new CvVacancy(
                vacancy.role(), vacancy.text(), translation == null ? null : translation.sourceLanguage());
        Optional<CvFitAdvice> advice =
                fits.find(vacancyId).filter(stored -> stored.cvId().equals(cv.cvId()));
        List<CvFinding> findings = advice.isPresent()
                ? checks.forVacancy(cv.extract(), read, advice.get().keywords())
                : checks.forVacancy(cv.extract(), read);
        return new CvFit(true, cv.hasText(), findings);
    }
}
