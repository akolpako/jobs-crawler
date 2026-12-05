package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.ForwardingModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ModelKeyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ApiKey NEW_KEY = new ApiKey("sk-test-1111111111111111WxYz");

    private static final Instant EARLIER = Instant.parse("2026-12-04T10:00:00Z");
    private static final OfferedModelFixture SONNET =
            OfferedModelFixture.of("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet");

    private final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    private final FakeModelCatalog catalog = new FakeModelCatalog();
    private final ModelKeyService service = new ModelKeyService(
            keys,
            new ModelSettingsService(
                    new FakeModelSettingsRepository(), new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
            catalog,
            new UnknownModelsLine(new FakeModelTables(ModelTableFixture.create().build())),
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

    @Nested
    class CheckKey {

        @Test
        void accepted_recordsOutcomeAndAllModels() {
            keys.save(ModelKeyFixture.create().build());
            catalog.offers(List.of(OfferedModelFixture.create().build(), SONNET.build()));

            service.checkKey();

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withCheck(NOW, KeyCheckOutcome.ACCEPTED)
                            .withOffered(NOW, OfferedModelFixture.create(), SONNET)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void accepted_answersWithOutcome() {
            keys.save(ModelKeyFixture.create().build());

            KeySummary checked = service.checkKey();

            assertThat(checked.check()).isEqualTo(new KeyCheck(NOW, KeyCheckOutcome.ACCEPTED));
        }

        @Test
        void accepted_asksWithStoredKey() {
            keys.save(ModelKeyFixture.create().build());

            service.checkKey();

            assertThat(catalog.asked()).containsExactly(new ApiKey(ModelKeyFixture.KEY));
        }

        @Test
        void rejectedAfterAccepted_dropsModelsOfEarlierCheck() {
            keys.save(acceptedEarlier());
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            assertThatThrownBy(service::checkKey).isInstanceOf(InvalidValueException.class);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withCheck(NOW, KeyCheckOutcome.REJECTED)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void rejected_isRefusedWithKeyRejected() {
            keys.save(ModelKeyFixture.create().build());
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            assertThatThrownBy(service::checkKey)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic did not accept the key: replace it");
        }

        @ParameterizedTest
        @EnumSource(value = ProviderFailure.class, names = "KEY_REJECTED", mode = EnumSource.Mode.EXCLUDE)
        void unreachable_keepsModelsOfEarlierCheck(ProviderFailure failure) {
            keys.save(acceptedEarlier());
            catalog.failsWith(failure);

            assertThatThrownBy(service::checkKey)
                    .isInstanceOf(ProviderUnreachableException.class)
                    .hasMessage("Anthropic cannot be reached now: try again later");

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withCheck(NOW, KeyCheckOutcome.UNREACHABLE)
                            .withOffered(EARLIER, SONNET)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void noKey_isRefusedWithoutAskingProvider() {
            assertThatThrownBy(service::checkKey)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic has no key: save one first");

            assertThat(catalog.asked()).isEmpty();
        }

        @Test
        void keyReplacedWhileAsking_leavesNewKeyUnchecked() {
            keys.save(ModelKeyFixture.create().build());
            ModelKeyService racing = new ModelKeyService(
                    new KeyReplacedAfterFirstRead(keys),
                    new ModelSettingsService(
                            new FakeModelSettingsRepository(), new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
                    catalog,
                    new UnknownModelsLine(new FakeModelTables()),
                    new MutableClock(NOW));

            racing.checkKey();

            assertThat(keys.find(ProviderKind.ANTHROPIC).orElseThrow().check()).isNull();
        }

        private ModelKey acceptedEarlier() {
            return ModelKeyFixture.create()
                    .withCheck(EARLIER, KeyCheckOutcome.ACCEPTED)
                    .withOffered(EARLIER, SONNET)
                    .build();
        }
    }

    private static final class KeyReplacedAfterFirstRead extends ForwardingModelKeyRepository {

        private boolean replaced;

        KeyReplacedAfterFirstRead(FakeModelKeyRepository keys) {
            super(keys);
        }

        @Override
        public Optional<ModelKey> find(ProviderKind provider) {
            Optional<ModelKey> found = super.find(provider);
            if (!replaced) {
                replaced = true;
                super.save(ModelKey.replacing(
                        provider, NEW_KEY, NOW, found.orElseThrow().version()));
            }
            return found;
        }
    }
}
