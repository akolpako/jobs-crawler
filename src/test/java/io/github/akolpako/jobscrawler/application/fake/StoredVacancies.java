package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Stores a vacancy in any status through the repository's own interface: a repository gives the id on insert, and
 * only a discovered vacancy can be inserted, so the vacancy is inserted discovered and then replaced. The replacement
 * takes the placeholder's source away, so every placeholder can use the same external id.
 */
public final class StoredVacancies {

    private static final String PLACEHOLDER = "placeholder";
    private static final TitleRules ANY_TITLE = new TitleRules(List.of("engineer"), List.of(), List.of());

    private StoredVacancies() {}

    /** @return the stored vacancy; its id is also its source's external id */
    public static Vacancy store(VacancyRepository vacancies, VacancyFixture fixture) {
        Vacancy placeholder = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create().withExternalId(PLACEHOLDER).build(), ANY_TITLE, null, Instant.EPOCH));
        Vacancy stored = fixture.withIdAndSource(placeholder.id()).build();
        vacancies.update(stored);
        return stored;
    }

    /** @return the vacancy the journey led, as the repository stored it */
    public static Vacancy store(VacancyRepository vacancies, Journey journey) {
        Vacancy led = journey.vacancy();
        if (led.id() == null) {
            return vacancies.insert(led);
        }
        Vacancy placeholder = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create().withExternalId(PLACEHOLDER).build(), ANY_TITLE, null, Instant.EPOCH));
        Vacancy stored = journey.vacancyWithId(
                Objects.requireNonNull(placeholder.id()), Objects.requireNonNull(placeholder.version()));
        vacancies.update(stored);
        return vacancies.findById(Objects.requireNonNull(stored.id())).orElseThrow();
    }
}
