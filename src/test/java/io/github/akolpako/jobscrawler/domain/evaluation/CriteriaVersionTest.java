package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CriteriaVersionTest {

    private static final Criteria CRITERIA = CriteriaFixture.create().build();
    private static final Instant CREATED = Instant.parse("2026-11-14T10:00:00Z");

    @Test
    void first_criteria_isVersionOne() {
        CriteriaVersion first = CriteriaVersion.first(CRITERIA, CREATED);

        assertThat(first).isEqualTo(new CriteriaVersion(1, CREATED, CRITERIA));
    }

    @Test
    void next_savedCriteria_isNextVersionCreatedNow() {
        Criteria edited = CriteriaFixture.create().withNotes("Be strict.").build();
        Instant saved = Instant.parse("2026-11-15T09:30:00Z");

        CriteriaVersion next = new CriteriaVersion(3, CREATED, CRITERIA).next(edited, saved);

        assertThat(next).isEqualTo(new CriteriaVersion(4, saved, edited));
    }

    @Test
    void new_versionZero_throws() {
        assertThatThrownBy(() -> new CriteriaVersion(0, CREATED, CRITERIA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Criteria versions start at 1");
    }
}
