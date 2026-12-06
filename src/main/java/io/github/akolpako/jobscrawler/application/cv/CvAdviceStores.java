package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.Objects;

/** What the recommendations on the CV read and write: the CV, those for vacancies, the vacancies, the settings. */
public record CvAdviceStores(
        CvRepository records, CvFitRepository fits, VacancyRepository vacancies, SettingsRepository settings) {

    public CvAdviceStores {
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(fits, "fits");
        Objects.requireNonNull(vacancies, "vacancies");
        Objects.requireNonNull(settings, "settings");
    }

    MainLanguage language() {
        return settings.find().map(Settings::language).orElse(MainLanguage.EN);
    }
}
