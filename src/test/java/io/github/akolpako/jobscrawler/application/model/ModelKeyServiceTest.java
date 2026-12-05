package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ModelKeyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ApiKey NEW_KEY = new ApiKey("sk-test-1111111111111111WxYz");

    private final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    private final ModelKeyService service = new ModelKeyService(
            keys,
            new ModelSettingsService(
                    new FakeModelSettingsRepository(), new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
            new MutableClock(NOW));

    @Test
    void key_none_isEmpty() {
        assertThat(service.key()).isEmpty();
    }

    @Test
    void saveKey_none_summarisesItWithoutKey() {
        KeySummary saved = service.saveKey(NEW_KEY);

        assertThat(saved).isEqualTo(new KeySummary(ProviderKind.ANTHROPIC, "WxYz", NOW, null));
    }

    @Test
    void saveKey_overCheckedKey_replacesItAndDropsCheck() {
        keys.save(ModelKeyFixture.create()
                .withCheck(Instant.parse("2026-12-04T10:00:00Z"), KeyCheckOutcome.ACCEPTED)
                .build());

        service.saveKey(NEW_KEY);

        assertThat(keys.find(ProviderKind.ANTHROPIC))
                .contains(ModelKeyFixture.create()
                        .withKey(NEW_KEY.value())
                        .withSavedAt(NOW)
                        .withVersion(1L)
                        .build());
    }

    @Test
    void deleteKey_stored_leavesNone() {
        keys.save(ModelKeyFixture.create().build());

        service.deleteKey();

        assertThat(service.key()).isEmpty();
    }
}
