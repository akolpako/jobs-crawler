package io.github.akolpako.jobscrawler.application.port.out.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import org.junit.jupiter.api.Test;

public abstract class SourceConfigRepositoryContract {

    private static final SourceConfig JOBSCH = SourceConfigFixture.create()
            .withId("jobsch")
            .withKeywords("java", "tech lead")
            .build();
    private static final SourceConfig LINKEDIN = SourceConfigFixture.create()
            .withId("linkedin")
            .disabled()
            .withKeywords("Senior Software Engineer")
            .build();

    protected abstract SourceConfigRepository repository();

    @Test
    void save_config_isFoundById() {
        SourceConfig saved = repository().save(JOBSCH);

        assertThat(repository().findById("jobsch")).contains(saved);
        assertThat(saved).isEqualTo(JOBSCH.withVersion(0L));
    }

    @Test
    void save_linkedAndUnlinkedLocations_areFoundAsSaved() {
        SourceConfig saved = repository()
                .save(SourceConfigFixture.create()
                        .withId("linkedin")
                        .withLocations(new SourceLocation("Switzerland", "place-ch"), SourceLocation.of("Bern"))
                        .build());

        assertThat(repository().findById("linkedin")).contains(saved);
    }

    @Test
    void save_cardCheckOn_isFoundOn() {
        repository().save(SourceConfigFixture.create().withCardCheck().build());

        assertThat(repository().findById("jobsch"))
                .get()
                .extracting(SourceConfig::cardCheck)
                .isEqualTo(true);
    }

    @Test
    void save_newConfigAlreadyStored_throwsConcurrentUpdate() {
        repository().save(JOBSCH);

        assertThatThrownBy(() -> repository().save(JOBSCH)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void save_staleVersion_throwsConcurrentUpdate() {
        SourceConfig saved = repository().save(JOBSCH);
        repository().save(saved);

        assertThatThrownBy(() -> repository().save(saved)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void findById_unknownId_isEmpty() {
        assertThat(repository().findById("jobsch")).isEmpty();
    }

    @Test
    void findAll_severalSaved_returnsOrderedById() {
        SourceConfig linkedin = repository().save(LINKEDIN);
        SourceConfig jobsch = repository().save(JOBSCH);

        assertThat(repository().findAll()).containsExactly(jobsch, linkedin);
    }

    @Test
    void delete_storedVersion_removesOnlyThatConfig() {
        SourceConfig jobsch = repository().save(JOBSCH);
        SourceConfig linkedin = repository().save(LINKEDIN);

        repository().delete(jobsch);

        assertThat(repository().findAll()).containsExactly(linkedin);
    }

    @Test
    void delete_staleVersion_throwsConcurrentUpdateAndKeepsIt() {
        SourceConfig saved = repository().save(JOBSCH);
        SourceConfig replaced = repository().save(saved);

        assertThatThrownBy(() -> repository().delete(saved)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(repository().findAll()).containsExactly(replaced);
    }

    @Test
    void delete_alreadyGone_doesNothing() {
        SourceConfig saved = repository().save(JOBSCH);
        repository().delete(saved);

        repository().delete(saved);

        assertThat(repository().findAll()).isEmpty();
    }

    @Test
    void delete_neverStored_throwsIllegalArgument() {
        assertThatThrownBy(() -> repository().delete(JOBSCH)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void save_sameId_replacesConfig() {
        SourceConfig saved = repository().save(JOBSCH);
        SourceConfig disabled = SourceConfigFixture.create()
                .withId("jobsch")
                .disabled()
                .withKeywords()
                .build();

        SourceConfig replaced = repository().save(disabled.withVersion(saved.version()));

        assertThat(repository().findAll())
                .containsExactly(disabled.withVersion(1L))
                .containsExactly(replaced);
    }
}
