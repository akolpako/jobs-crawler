package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

public abstract class CriteriaRepositoryContract {

    private static final CriteriaVersion FIRST =
            CriteriaFixture.create().firstVersion(Instant.parse("2026-11-14T10:00:00Z"));
    private static final CriteriaVersion SECOND =
            FIRST.next(CriteriaFixture.create().withNotes("Be strict.").build(), Instant.parse("2026-11-15T10:00:00Z"));

    protected abstract CriteriaRepository repository();

    @Test
    void findActive_nothingStored_isEmpty() {
        assertThat(repository().findActive()).isEmpty();
    }

    @Test
    void insert_firstVersion_isActive() {
        repository().insert(FIRST);

        assertThat(repository().findActive()).contains(FIRST);
    }

    @Test
    void insert_nextVersion_becomesActive() {
        repository().insert(FIRST);

        repository().insert(SECOND);

        assertThat(repository().findActive()).contains(SECOND);
    }

    @Test
    void insert_labels_areStored() {
        CriteriaVersion labelled = CriteriaFixture.create()
                .withHardRules(
                        new HardRule("office_days", "Office", "4 or 5 days", "Office days not stated", "Up to 3 days"))
                .withMinus(new Rule(1, "Consulting or body leasing", -3, "Consulting"), new Rule(5, "Red flag", -2))
                .firstVersion(Instant.parse("2026-11-14T10:00:00Z"));

        repository().insert(labelled);

        assertThat(repository().findActive()).contains(labelled);
    }

    @Test
    void insert_countriesOfHardRule_areStored() {
        CriteriaVersion withCountries = CriteriaFixture.create()
                .withHardRules(new HardRule(
                        "country", "Country", "Office outside Switzerland", null, null, List.of("CH", "LI")))
                .firstVersion(Instant.parse("2026-11-14T10:00:00Z"));

        repository().insert(withCountries);

        assertThat(repository().findActive()).contains(withCountries);
    }

    @Test
    void insert_sameVersionTwice_isRejected() {
        repository().insert(FIRST);
        CriteriaVersion sameNumber = new CriteriaVersion(1, SECOND.createdAt(), SECOND.criteria());

        assertThatThrownBy(() -> repository().insert(sameNumber))
                .isInstanceOf(DuplicateCriteriaVersionException.class)
                .hasMessageContaining("Criteria version 1 is already stored");
    }

    @Test
    void findByVersion_olderVersion_isFound() {
        repository().insert(FIRST);
        repository().insert(SECOND);

        assertThat(repository().findByVersion(1)).contains(FIRST);
    }

    @Test
    void findByVersion_unknownVersion_isEmpty() {
        repository().insert(FIRST);

        assertThat(repository().findByVersion(2)).isEmpty();
    }

    @Test
    void findAll_twoVersions_newestFirst() {
        repository().insert(FIRST);
        repository().insert(SECOND);

        assertThat(repository().findAll()).containsExactly(SECOND, FIRST);
    }
}
