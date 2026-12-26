package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.ForwardingProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ProviderCheckServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ApiKey NEW_KEY = new ApiKey("sk-test-1111111111111111WxYz");
    private static final ApiKey LATER_KEY = new ApiKey("sk-test-2222222222222222QrSt");
    private static final ProviderAccess NEW_ACCESS = ProviderAccess.of(NEW_KEY);
    private static final ProviderAccess LATER_ACCESS = ProviderAccess.of(LATER_KEY);

    private static final Instant EARLIER = Instant.parse("2026-12-04T10:00:00Z");
    private static final OfferedModelFixture SONNET =
            OfferedModelFixture.of("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet");

    private final FakeProviderAccessRepository keys = new FakeProviderAccessRepository();
    private final FakeModelCatalog catalog = new FakeModelCatalog();
    private final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    private final ProviderCheckService service = serviceOf(keys, catalog);

    @Test
    void save_noPlanYet_keepsTheFirstPlanGiven() {
        save(service, NEW_KEY);

        assertThat(settings.find())
                .contains(AiSettings.preset(ModelTier.BALANCED).withVersion(0L));
    }

    @Test
    void save_planSaved_leavesIt() {
        AiSettings plan = settings.save(AiSettingsFixture.differentPerTask().build());

        save(service, NEW_KEY);

        assertThat(settings.find()).contains(plan);
    }

    @Nested
    class Save {

        @Test
        void accepted_storesKeyWithOutcomeAndModelsInOneWrite() {
            catalog.offers(List.of(OfferedModelFixture.create().build(), SONNET.build()));

            save(service, NEW_KEY);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withKey(NEW_KEY.value())
                            .withSavedAt(NOW)
                            .withCheck(NOW, KeyCheckOutcome.ACCEPTED)
                            .withOffered(NOW, OfferedModelFixture.create(), SONNET)
                            .withVersion(0L)
                            .build());
        }

        @Test
        void accepted_summarisesItWithoutKey() {
            KeySummary saved = save(service, NEW_KEY);

            assertThat(saved)
                    .isEqualTo(new KeySummary(
                            ProviderKind.ANTHROPIC, "WxYz", NOW, new KeyCheck(NOW, KeyCheckOutcome.ACCEPTED)));
        }

        @Test
        void accepted_asksQuicklyWithNewKey() {
            save(service, NEW_KEY);

            assertThat(catalog.askedQuickly()).containsExactly(NEW_ACCESS);
            assertThat(catalog.asked()).isEmpty();
        }

        @Test
        void rejectedWithoutEarlierKey_isRefusedAndStoresNothing() {
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            assertThatThrownBy(() -> save(service, NEW_KEY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic did not accept the key: check it or create a new one");

            assertThat(keys.find(ProviderKind.ANTHROPIC)).isEmpty();
        }

        @Test
        void rejectedOverEarlierKey_leavesItWithItsCheckAndModels() {
            keys.save(acceptedEarlier());
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            assertThatThrownBy(() -> save(service, NEW_KEY)).isInstanceOf(InvalidValueException.class);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withCheck(EARLIER, KeyCheckOutcome.ACCEPTED)
                            .withOffered(EARLIER, SONNET)
                            .withVersion(0L)
                            .build());
        }

        @ParameterizedTest
        @EnumSource(value = ProviderFailure.class, names = "KEY_REJECTED", mode = EnumSource.Mode.EXCLUDE)
        void unreachableWithoutEarlierKey_storesKeyUnchecked(ProviderFailure failure) {
            catalog.failsWith(failure);

            save(service, NEW_KEY);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withKey(NEW_KEY.value())
                            .withSavedAt(NOW)
                            .withCheck(NOW, KeyCheckOutcome.UNREACHABLE)
                            .withVersion(0L)
                            .build());
        }

        @Test
        void unreachableOverEarlierKey_replacesItWithoutItsModels() {
            keys.save(acceptedEarlier());
            catalog.failsWith(ProviderFailure.UNAVAILABLE);

            save(service, NEW_KEY);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withKey(NEW_KEY.value())
                            .withSavedAt(NOW)
                            .withCheck(NOW, KeyCheckOutcome.UNREACHABLE)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void keyDeletedWhileAsking_storesNewKey() {
            keys.save(acceptedEarlier());
            ProviderCheckService racing = serviceOf(keys, new KeyDeletedWhileAsked(catalog, keys));

            save(racing, NEW_KEY);

            assertThat(keys.find(ProviderKind.ANTHROPIC)).map(ModelKey::access).contains(NEW_ACCESS);
        }

        @Test
        void anotherKeySavedWhileAsking_isReplacedByLaterWrite() {
            ProviderCheckService racing = serviceOf(keys, new KeySavedWhileAsked(catalog, keys));

            save(racing, NEW_KEY);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withKey(NEW_KEY.value())
                            .withSavedAt(NOW)
                            .withCheck(NOW, KeyCheckOutcome.ACCEPTED)
                            .withOffered(NOW)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void anotherWriteBetweenReadAndSave_isRetried() {
            keys.save(ModelKeyFixture.create().build());
            ProviderCheckService racing = serviceOf(new KeyReplacedAfterFirstRead(keys), catalog);

            save(racing, LATER_KEY);

            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create()
                            .withKey(LATER_KEY.value())
                            .withSavedAt(NOW)
                            .withCheck(NOW, KeyCheckOutcome.ACCEPTED)
                            .withOffered(NOW)
                            .withVersion(2L)
                            .build());
        }
    }

    @Nested
    class Check {

        @Test
        void accepted_recordsOutcomeAndAllModels() {
            keys.save(ModelKeyFixture.create().build());
            catalog.offers(List.of(OfferedModelFixture.create().build(), SONNET.build()));

            service.check(ProviderKind.ANTHROPIC);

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

            KeySummary checked = service.check(ProviderKind.ANTHROPIC);

            assertThat(checked.check()).isEqualTo(new KeyCheck(NOW, KeyCheckOutcome.ACCEPTED));
        }

        @Test
        void accepted_asksWithStoredKey() {
            keys.save(ModelKeyFixture.create().build());

            service.check(ProviderKind.ANTHROPIC);

            assertThat(catalog.asked()).containsExactly(ProviderAccess.of(new ApiKey(ModelKeyFixture.KEY)));
        }

        @Test
        void rejectedAfterAccepted_dropsModelsOfEarlierCheck() {
            keys.save(acceptedEarlier());
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            assertThatThrownBy(() -> service.check(ProviderKind.ANTHROPIC)).isInstanceOf(InvalidValueException.class);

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

            assertThatThrownBy(() -> service.check(ProviderKind.ANTHROPIC))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic did not accept the key: check it or create a new one");
        }

        @ParameterizedTest
        @EnumSource(value = ProviderFailure.class, names = "KEY_REJECTED", mode = EnumSource.Mode.EXCLUDE)
        void unreachable_keepsModelsOfEarlierCheck(ProviderFailure failure) {
            keys.save(acceptedEarlier());
            catalog.failsWith(failure);

            assertThatThrownBy(() -> service.check(ProviderKind.ANTHROPIC))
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
            assertThatThrownBy(() -> service.check(ProviderKind.ANTHROPIC))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic has no key: save one first");

            assertThat(catalog.asked()).isEmpty();
        }

        @Test
        void keyReplacedWhileAsking_leavesNewKeyUnchecked() {
            keys.save(ModelKeyFixture.create().build());
            ProviderCheckService racing = serviceOf(new KeyReplacedAfterFirstRead(keys), catalog);

            racing.check(ProviderKind.ANTHROPIC);

            assertThat(keys.find(ProviderKind.ANTHROPIC).orElseThrow().check()).isNull();
        }
    }

    private static KeySummary save(ProviderCheckService target, ApiKey key) {
        return target.save(ProviderKind.ANTHROPIC, ProviderAccess.of(key), AiSettings.UNSAVED);
    }

    private ProviderCheckService serviceOf(ProviderAccessRepository keys, ModelCatalog catalog) {
        return new ProviderCheckService(
                keys,
                settings,
                catalog,
                new UnknownModelsLine(
                        new FakeModelTables(ModelTableFixture.create().build())),
                new MutableClock(NOW));
    }

    private static ModelKey acceptedEarlier() {
        return ModelKeyFixture.create()
                .withCheck(EARLIER, KeyCheckOutcome.ACCEPTED)
                .withOffered(EARLIER, SONNET)
                .build();
    }

    private static final class KeyDeletedWhileAsked extends ForwardingModelCatalog {

        private final ProviderAccessRepository keys;

        KeyDeletedWhileAsked(ModelCatalog catalog, ProviderAccessRepository keys) {
            super(catalog);
            this.keys = keys;
        }

        @Override
        public List<OfferedModel> modelsQuickly(ProviderKind provider, ProviderAccess access) {
            keys.delete(provider);
            return super.modelsQuickly(provider, access);
        }
    }

    private static final class KeySavedWhileAsked extends ForwardingModelCatalog {

        private final ProviderAccessRepository keys;

        KeySavedWhileAsked(ModelCatalog catalog, ProviderAccessRepository keys) {
            super(catalog);
            this.keys = keys;
        }

        @Override
        public List<OfferedModel> modelsQuickly(ProviderKind provider, ProviderAccess access) {
            keys.save(ModelKey.replacing(provider, LATER_ACCESS, NOW, null));
            return super.modelsQuickly(provider, access);
        }
    }

    private static final class KeyReplacedAfterFirstRead extends ForwardingProviderAccessRepository {

        private boolean replaced;

        KeyReplacedAfterFirstRead(FakeProviderAccessRepository keys) {
            super(keys);
        }

        @Override
        public Optional<ModelKey> find(ProviderKind provider) {
            Optional<ModelKey> found = super.find(provider);
            if (!replaced) {
                replaced = true;
                super.save(ModelKey.replacing(
                        provider, NEW_ACCESS, NOW, found.orElseThrow().version()));
            }
            return found;
        }
    }
}
