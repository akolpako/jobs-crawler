package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModelKeyTest {

    private static final Instant EARLIER = Instant.parse("2026-12-04T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ModelKey ACCEPTED_EARLIER = ModelKeyFixture.create()
            .withCheck(EARLIER, KeyCheckOutcome.ACCEPTED)
            .withOffered(EARLIER, OfferedModelFixture.create())
            .build();
    private static final List<OfferedModel> SONNET =
            List.of(OfferedModelFixture.of("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet")
                    .build());

    @Test
    void checked_accepted_keepsNewModels() {
        ModelKey checked = ACCEPTED_EARLIER.checked(new KeyCheck(NOW, KeyCheckOutcome.ACCEPTED), SONNET);

        assertThat(checked.offered()).isEqualTo(new OfferedModels(NOW, SONNET));
    }

    @Test
    void checked_rejected_dropsModelsOfEarlierCheck() {
        ModelKey checked = ACCEPTED_EARLIER.checked(new KeyCheck(NOW, KeyCheckOutcome.REJECTED), SONNET);

        assertThat(checked.offered()).isNull();
    }

    @Test
    void checked_unreachable_keepsModelsOfEarlierCheck() {
        ModelKey checked = ACCEPTED_EARLIER.checked(new KeyCheck(NOW, KeyCheckOutcome.UNREACHABLE), SONNET);

        assertThat(checked.offered()).isEqualTo(ACCEPTED_EARLIER.offered());
    }

    @Test
    void checked_any_recordsOutcome() {
        ModelKey checked = ACCEPTED_EARLIER.checked(new KeyCheck(NOW, KeyCheckOutcome.UNREACHABLE), SONNET);

        assertThat(checked.check()).isEqualTo(new KeyCheck(NOW, KeyCheckOutcome.UNREACHABLE));
    }
}
