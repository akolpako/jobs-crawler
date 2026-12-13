package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

public abstract class RefusalResetsContract {

    protected static final Instant EARLY = Instant.parse("2026-12-02T09:00:00Z");
    protected static final Instant LATE = Instant.parse("2026-12-02T14:05:00Z");

    protected abstract RefusalResets resets();

    @Test
    void last_neverReset_isEmpty() {
        assertThat(resets().last()).isEmpty();
    }

    @Test
    void last_afterAnEarlierThenALaterReset_isTheLater() {
        resets().record(EARLY);
        resets().record(LATE);

        assertThat(resets().last()).contains(LATE);
    }

    @Test
    void last_afterAnEarlierResetRecordedLate_keepsTheLater() {
        resets().record(LATE);
        resets().record(EARLY);

        assertThat(resets().last()).contains(LATE);
    }

    @Test
    void byVacancy_neverReset_isEmpty() {
        resets().record(EARLY);

        assertThat(resets().byVacancy()).isEmpty();
    }

    @Test
    void byVacancy_twoVacancies_keepsTheLaterTimeOfEach() {
        resets().record("vacancy-1", LATE);
        resets().record("vacancy-1", EARLY);
        resets().record("vacancy-2", EARLY);

        assertThat(resets().byVacancy())
                .containsExactlyInAnyOrderEntriesOf(Map.of("vacancy-1", LATE, "vacancy-2", EARLY));
    }

    @Test
    void last_afterAResetOfOneVacancy_isEmpty() {
        resets().record("vacancy-1", LATE);

        assertThat(resets().last()).isEmpty();
    }
}
