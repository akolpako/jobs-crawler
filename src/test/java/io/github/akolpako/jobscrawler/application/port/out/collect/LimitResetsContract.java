package io.github.akolpako.jobscrawler.application.port.out.collect;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

public abstract class LimitResetsContract {

    protected static final Instant EARLY = Instant.parse("2026-12-02T09:00:00Z");
    protected static final Instant LATE = Instant.parse("2026-12-02T14:05:00Z");

    protected abstract LimitResets resets();

    @Test
    void last_neverReset_isEmpty() {
        assertThat(resets().last("linkedin")).isEmpty();
    }

    @Test
    void last_afterAnEarlierThenALaterReset_isTheLater() {
        resets().record("linkedin", EARLY);
        resets().record("linkedin", LATE);

        assertThat(resets().last("linkedin")).contains(LATE);
    }

    @Test
    void last_afterAnEarlierResetRecordedLate_keepsTheLater() {
        resets().record("linkedin", LATE);
        resets().record("linkedin", EARLY);

        assertThat(resets().last("linkedin")).contains(LATE);
    }

    @Test
    void last_otherSourceReset_isEmpty() {
        resets().record("jobsch", LATE);

        assertThat(resets().last("linkedin")).isEmpty();
    }
}
