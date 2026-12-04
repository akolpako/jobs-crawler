package io.github.akolpako.jobscrawler.application.vacancy;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TranslationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T09:00:00Z");
    private static final String GERMAN = "Wir bauen Zahlungssysteme mit Java und Spring.";
    private static final String ENGLISH = "We build payment systems with Java and Spring.";

    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final TranslationService service = new TranslationService(vacancies, new MutableClock(NOW));

    @Test
    void translate_ratedVacancy_storesTranslation() {
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withText(GERMAN).rated(Band.GREEN, 1));

        service.translate(vacancy.id(), "de", "en", ENGLISH);

        assertThat(vacancies.findById(vacancy.id()))
                .get(VacancyAssert.VACANCY)
                .hasTranslation(new Translation("de", MainLanguage.EN, ENGLISH, NOW));
    }

    @Test
    void translate_ratedVacancy_returnsStoredVacancy() {
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withText(GERMAN).rated(Band.GREEN, 1));

        Vacancy translated = service.translate(vacancy.id(), "de", "en", ENGLISH);

        VacancyAssert.assertThat(translated)
                .hasTranslation(new Translation("de", MainLanguage.EN, ENGLISH, NOW))
                .hasVersion(vacancies.findById(vacancy.id()).orElseThrow().version());
    }

    @Test
    void translate_unknownVacancy_throws() {
        assertThatThrownBy(() -> service.translate("missing", "de", "en", ENGLISH))
                .isInstanceOf(UnknownVacancyException.class);
    }

    @Test
    void translate_filteredVacancy_storesNothing() {
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withText(GERMAN).filteredBy("language", "Wir", 1));

        assertThatThrownBy(() -> service.translate(vacancy.id(), "de", "en", ENGLISH))
                .isInstanceOf(IllegalTransitionException.class);
        assertThat(vacancies.findById(vacancy.id())).get(VacancyAssert.VACANCY).hasTranslation(null);
    }
}
