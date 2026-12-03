package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.domain.config.PassWordUse;
import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import io.github.akolpako.jobscrawler.domain.config.TitleOutcomes;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.config.TitleRulesChange;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import java.util.List;
import org.junit.jupiter.api.Test;

class TitleAuditServiceTest {

    private static final TitleRules SAVED = new TitleRules(List.of("java"), List.of("junior"), List.of());

    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final TitleAuditService service = new TitleAuditService(settings, vacancies);

    private void storeSettingsAndTwoVacancies() {
        settings.save(SettingsFixture.create().withTitleRules(SAVED).build());
        StoredVacancies.store(
                vacancies,
                VacancyFixture.create()
                        .withIdAndSource("a1")
                        .withRole("Java Lead")
                        .rated(Band.GREEN, 1));
        StoredVacancies.store(
                vacancies,
                VacancyFixture.create()
                        .withIdAndSource("a2")
                        .withRole("Junior Java Developer")
                        .titleRejected("junior"));
    }

    @Test
    void audit_storedVacancies_judgesTheirTitlesBySavedRules() {
        storeSettingsAndTwoVacancies();

        TitleAudit audit = service.audit();

        assertThat(audit.pass()).containsExactly(new PassWordUse("java", 1, 1, new TitleOutcomes(1, 0, 0, 0, 0)));
    }

    @Test
    void preview_changedRules_countsAgainstSavedRules() {
        storeSettingsAndTwoVacancies();

        TitleRulesChange change = service.preview(new TitleRules(List.of("java"), List.of("lead"), List.of()));

        assertThat(change).isEqualTo(new TitleRulesChange(1, 1));
    }

    @Test
    void audit_noSettings_throws() {
        assertThatThrownBy(service::audit).isInstanceOf(SettingsNotConfiguredException.class);
    }
}
