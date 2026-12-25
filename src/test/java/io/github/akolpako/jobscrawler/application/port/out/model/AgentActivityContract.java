package io.github.akolpako.jobscrawler.application.port.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

public abstract class AgentActivityContract {

    protected static final Instant FIRST = Instant.parse("2026-12-02T09:00:00Z");

    protected abstract AgentActivity activity();

    @Test
    void lastUse_neverUsed_isEmpty() {
        assertThat(activity().lastUse()).isEmpty();
    }

    @Test
    void lastUse_usedOnce_isThatTime() {
        activity().used(FIRST);

        assertThat(activity().lastUse()).contains(FIRST);
    }

    @Test
    void lastUse_usedAgainWithinAMinute_keepsTheFirst() {
        activity().used(FIRST);
        activity().used(FIRST.plusSeconds(60));

        assertThat(activity().lastUse()).contains(FIRST);
    }

    @Test
    void lastUse_usedAgainAfterAMinute_isTheLater() {
        activity().used(FIRST);
        activity().used(FIRST.plusSeconds(61));

        assertThat(activity().lastUse()).contains(FIRST.plusSeconds(61));
    }

    @Test
    void lastUse_earlierUseRecordedLate_keepsTheLater() {
        activity().used(FIRST);
        activity().used(FIRST.minusSeconds(3600));

        assertThat(activity().lastUse()).contains(FIRST);
    }
}
