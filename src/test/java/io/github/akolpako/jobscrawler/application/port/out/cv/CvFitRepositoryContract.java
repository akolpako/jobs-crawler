package io.github.akolpako.jobscrawler.application.port.out.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import java.time.Instant;
import org.junit.jupiter.api.Test;

public abstract class CvFitRepositoryContract {

    private static final Instant BEFORE_BOTH = Instant.parse("2026-12-01T09:00:00Z");
    private static final Instant AFTER_BOTH = Instant.parse("2026-12-01T10:00:00Z");

    protected abstract CvFitRepository repository();

    @Test
    void find_nothingSaved_isEmpty() {
        assertThat(repository().find("vacancy-1")).isEmpty();
    }

    @Test
    void save_first_isFoundWithFirstVersion() {
        CvFitAdvice saved = repository().save(CvFitAdviceFixture.create().build());

        assertThat(repository().find("vacancy-1")).contains(saved);
        assertThat(saved).isEqualTo(CvFitAdviceFixture.create().withVersion(0L).build());
    }

    @Test
    void save_overReadVersion_replacesIt() {
        repository().save(CvFitAdviceFixture.create().build());

        repository()
                .save(CvFitAdviceFixture.create()
                        .withRunId("run-3")
                        .withVersion(0L)
                        .build());

        assertThat(repository().find("vacancy-1"))
                .contains(CvFitAdviceFixture.create()
                        .withRunId("run-3")
                        .withVersion(1L)
                        .build());
    }

    @Test
    void save_firstWhileStored_throwsConcurrentUpdate() {
        repository().save(CvFitAdviceFixture.create().build());

        assertThatThrownBy(() -> repository().save(CvFitAdviceFixture.create().build()))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void deleteOfCv_otherUploadStored_deletesOnlyThoseOfTheCv() {
        repository().save(CvFitAdviceFixture.create().build());
        repository()
                .save(CvFitAdviceFixture.create()
                        .withVacancyId("vacancy-2")
                        .withCvId("cv-2")
                        .build());

        repository().deleteOfCv("cv-1");

        assertThat(repository().find("vacancy-1")).isEmpty();
        assertThat(repository().find("vacancy-2")).isPresent();
    }

    @Test
    void deleteAll_twoStored_leavesNone() {
        repository().save(CvFitAdviceFixture.create().build());
        repository().save(CvFitAdviceFixture.create().withVacancyId("vacancy-2").build());

        repository().deleteAll();

        assertThat(repository().find("vacancy-1")).isEmpty();
        assertThat(repository().find("vacancy-2")).isEmpty();
    }

    @Test
    void deleteOrphans_oldOfOtherUpload_deletesItAndKeepsThoseOfTheCv() {
        repository().save(CvFitAdviceFixture.create().build());
        repository()
                .save(CvFitAdviceFixture.create()
                        .withVacancyId("vacancy-2")
                        .withCvId("cv-2")
                        .build());

        long deleted = repository().deleteOrphans("cv-1", AFTER_BOTH);

        assertThat(deleted).isEqualTo(1L);
        assertThat(repository().find("vacancy-1")).isPresent();
    }

    @Test
    void deleteOrphans_youngerThanTheAge_keepsThem() {
        repository().save(CvFitAdviceFixture.create().withCvId("cv-2").build());

        long deleted = repository().deleteOrphans("cv-1", BEFORE_BOTH);

        assertThat(deleted).isZero();
    }
}
