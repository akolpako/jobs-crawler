package io.github.akolpako.jobscrawler.application.port.out.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import org.junit.jupiter.api.Test;

public abstract class CvRepositoryContract {

    private static final Cv FIRST = CvFixture.create().build();
    private static final Cv SECOND =
            CvFixture.create().withCvId("cv-2").asDocx().build();

    protected abstract CvRepository repository();

    @Test
    void find_nothingSaved_isEmpty() {
        assertThat(repository().find()).isEmpty();
    }

    @Test
    void save_first_isFoundWithFirstVersion() {
        Cv saved = repository().save(FIRST);

        assertThat(repository().find()).contains(saved);
        assertThat(saved).isEqualTo(CvFixture.create().withVersion(0L).build());
    }

    @Test
    void save_overReadVersion_replacesIt() {
        Cv saved = repository().save(FIRST);

        repository()
                .save(CvFixture.create()
                        .withCvId("cv-2")
                        .asDocx()
                        .withVersion(saved.version())
                        .build());

        assertThat(repository().find())
                .contains(CvFixture.create()
                        .withCvId("cv-2")
                        .asDocx()
                        .withVersion(1L)
                        .build());
    }

    @Test
    void save_firstWhileStored_throwsConcurrentUpdate() {
        repository().save(FIRST);

        assertThatThrownBy(() -> repository().save(SECOND)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void save_staleVersion_throwsConcurrentUpdate() {
        Cv saved = repository().save(FIRST);
        repository().save(saved);

        assertThatThrownBy(() -> repository().save(saved)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void delete_readVersion_returnsDeletedAndLeavesNone() {
        repository().save(FIRST);

        Cv deleted = repository().delete(0L);

        assertThat(deleted).isEqualTo(CvFixture.create().withVersion(0L).build());
        assertThat(repository().find()).isEmpty();
    }

    @Test
    void delete_staleVersion_throwsConcurrentUpdateAndKeepsIt() {
        Cv saved = repository().save(FIRST);
        repository().save(saved);

        assertThatThrownBy(() -> repository().delete(0L)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(repository().find()).isPresent();
    }

    @Test
    void delete_nothingStored_throwsConcurrentUpdate() {
        assertThatThrownBy(() -> repository().delete(0L)).isInstanceOf(ConcurrentUpdateException.class);
    }
}
