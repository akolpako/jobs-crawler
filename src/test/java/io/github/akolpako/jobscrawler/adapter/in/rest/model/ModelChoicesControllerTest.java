package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class ModelChoicesControllerTest {

    private static final Instant CHECKED = Instant.parse("2026-12-05T09:05:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private FakeProviderAccessRepository keys;

    @BeforeEach
    void noKey() {
        keys.delete(ProviderKind.ANTHROPIC);
    }

    @Test
    void get_beforeCheck_givesExpectedModelsWithAvailabilityUnknown() {
        keys.save(ModelKeyFixture.create().build());

        assertThat(mvc.get().uri("/api/model/choices")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"provider": "anthropic", "auto": true, "checkedAt": null, "pricesAsOf": "2026-12-05",
                 "profile": {"vacancies": 100, "rated": 40, "briefs": 24, "laterBriefs": 10, "translated": 40},
                 "tiers": [
                   {"tier": "economy", "small": "claude-haiku-5-5", "large": "claude-haiku-5-5",
                    "smallFallback": false, "largeFallback": false},
                   {"tier": "balanced", "small": "claude-haiku-5-5", "large": "claude-sonnet-5-5",
                    "smallFallback": false, "largeFallback": false},
                   {"tier": "quality", "small": "claude-sonnet-5-5", "large": "claude-opus-5-5",
                    "smallFallback": false, "largeFallback": false}],
                 "models": [
                   {"id": "claude-haiku-5-5", "name": "Claude Haiku 5.5", "line": "haiku", "lifecycle": null,
                    "available": null, "priced": true, "known": true, "webSearch": null,
                    "cost": {"filter": 0.0200, "translation": 0.0380, "rating": 0.0120, "briefs": 0.7680,
                             "laterBriefs": 0.3200}},
                   {"id": "claude-haiku-4-5-20251001", "available": null},
                   {"id": "claude-sonnet-5-5", "available": null},
                   {"id": "claude-opus-5-5", "available": null}]}""");
    }

    @Test
    void get_afterCheck_givesOfferedModelsWithFallbackCostAndUnknownOnes() {
        keys.save(ModelKeyFixture.create()
                .withCheck(CHECKED, KeyCheckOutcome.ACCEPTED)
                .withOffered(
                        CHECKED,
                        OfferedModelFixture.create(),
                        OfferedModelFixture.of(ModelTableFixture.OPUS, "Claude Opus 5.5", "opus"),
                        OfferedModelFixture.of("claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet")
                                .withWebSearch(null))
                .build());

        assertThat(mvc.get().uri("/api/model/choices")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"checkedAt": "2026-12-05T09:05:00Z",
                 "tiers": [
                   {"tier": "economy", "small": "claude-haiku-5-5", "large": "claude-haiku-5-5",
                    "smallFallback": false, "largeFallback": false},
                   {"tier": "balanced", "small": "claude-haiku-5-5", "large": "claude-opus-5-5",
                    "smallFallback": false, "largeFallback": true,
                    "smallPreferred": "claude-haiku-5-5", "largePreferred": "claude-sonnet-5-5"},
                   {"tier": "quality", "small": "claude-haiku-5-5", "large": "claude-opus-5-5",
                    "smallFallback": true, "largeFallback": false,
                    "smallPreferred": "claude-sonnet-5-5", "largePreferred": "claude-opus-5-5"}],
                 "models": [
                   {"id": "claude-haiku-5-5", "lifecycle": "active", "available": true, "known": true,
                    "webSearch": true},
                   {"id": "claude-haiku-4-5-20251001", "available": false},
                   {"id": "claude-sonnet-5-5", "available": false},
                   {"id": "claude-opus-5-5", "available": true,
                    "cost": {"filter": 0.8000, "translation": 1.5200, "rating": 0.4800, "briefs": 2.6400,
                             "laterBriefs": 1.1000}},
                   {"id": "claude-sonnet-5-7", "name": "Claude Sonnet 5.7", "line": "sonnet", "lifecycle": "active",
                    "available": true, "priced": false, "known": false, "webSearch": null, "cost": null}]}""");
    }
}
