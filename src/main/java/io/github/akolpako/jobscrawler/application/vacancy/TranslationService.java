package io.github.akolpako.jobscrawler.application.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Clock;
import org.jspecify.annotations.Nullable;

/** A translation that lost to a concurrent write of the vacancy is stored again on the vacancy read anew. */
public class TranslationService implements TranslateUseCase {

    private final VacancyRepository vacancies;
    private final Clock clock;

    public TranslationService(VacancyRepository vacancies, Clock clock) {
        this.vacancies = vacancies;
        this.clock = clock;
    }

    @Override
    public Vacancy translate(String vacancyId, String sourceLanguage, String targetLanguage, @Nullable String text) {
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
            vacancy.translate(sourceLanguage, targetLanguage, text, clock.instant());
            return vacancies.update(vacancy);
        });
    }
}
