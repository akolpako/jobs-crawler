package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvVacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Optional;

/** Runs the checks of the CV that need no model on the stored CV and, for a vacancy, on its text. */
public class CvCheckService implements CheckCvUseCase {

    private final CvChecks checks;
    private final CvRepository records;
    private final VacancyRepository vacancies;

    public CvCheckService(CvChecks checks, CvRepository records, VacancyRepository vacancies) {
        this.checks = checks;
        this.records = records;
        this.vacancies = vacancies;
    }

    @Override
    public List<CvFinding> findings(Cv cv) {
        return checks.general(cv);
    }

    @Override
    public CvFit fit(String vacancyId) {
        Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
        Optional<Cv> cv = records.find();
        if (cv.isEmpty()) {
            return new CvFit(false, List.of());
        }
        Translation translation = vacancy.translation();
        CvVacancy read = new CvVacancy(
                vacancy.role(), vacancy.text(), translation == null ? null : translation.sourceLanguage());
        return new CvFit(true, checks.forVacancy(cv.get().extract(), read));
    }
}
