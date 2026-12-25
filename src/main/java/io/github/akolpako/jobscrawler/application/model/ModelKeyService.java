package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the key of the provider the AI settings name. A new key is written once, after the provider answered about it
 * and together with that answer; no write waits on the provider, and of two writes the later one wins.
 */
public class ModelKeyService implements ManageModelKeyUseCase {

    private static final Logger log = LoggerFactory.getLogger(ModelKeyService.class);

    private final ModelKeyRepository keys;
    private final ModelSettingsRepository settings;
    private final ModelCatalog catalog;
    private final UnknownModelsLine unknownModels;
    private final Clock clock;

    public ModelKeyService(
            ModelKeyRepository keys,
            ModelSettingsRepository settings,
            ModelCatalog catalog,
            UnknownModelsLine unknownModels,
            Clock clock) {
        this.keys = keys;
        this.settings = settings;
        this.catalog = catalog;
        this.unknownModels = unknownModels;
        this.clock = clock;
    }

    @Override
    public ProviderKind provider() {
        return settings.find().orElse(AiSettings.UNSAVED).provider();
    }

    @Override
    public Optional<KeySummary> key() {
        return keys.find(provider()).map(KeySummary::of);
    }

    @Override
    public KeySummary saveKey(ApiKey key) {
        ProviderKind provider = provider();
        Answer answer = askAboutNewKey(provider, key);
        Instant now = clock.instant();
        KeyCheck check = new KeyCheck(now, answer.outcome());
        keepPlan();
        return KeySummary.of(OptimisticRetry.call(() -> keys.save(ModelKey.replacing(
                        provider,
                        key,
                        now,
                        keys.find(provider).map(ModelKey::version).orElse(null))
                .checked(check, answer.models()))));
    }

    // The server works with this plan while none is saved; from the first key on it is one the user has.
    private void keepPlan() {
        if (settings.find().isPresent()) {
            return;
        }
        try {
            settings.save(AiSettings.UNSAVED);
        } catch (ConcurrentUpdateException e) {
            log.debug("The plan was saved meanwhile", e);
        }
    }

    // Someone waits at the form, so the provider is asked quickly; only its refusal keeps the key out of the store.
    private Answer askAboutNewKey(ProviderKind provider, ApiKey key) {
        try {
            List<OfferedModel> models = catalog.modelsQuickly(provider, key);
            unknownModels.log(provider, models);
            return new Answer(KeyCheckOutcome.ACCEPTED, models);
        } catch (ProviderException e) {
            if (e.failure() == ProviderFailure.KEY_REJECTED) {
                throw rejected(provider, e);
            }
            log.warn("The new key is stored unchecked: {}", e.getMessage());
            return new Answer(KeyCheckOutcome.UNREACHABLE, List.of());
        }
    }

    private static InvalidValueException rejected(ProviderKind provider, ProviderException cause) {
        return new InvalidValueException(ModelRefusal.KEY_REJECTED.with(provider.display()), cause);
    }

    @Override
    public KeySummary checkKey() {
        ProviderKind provider = provider();
        ApiKey key = keys.find(provider)
                .map(ModelKey::key)
                .orElseThrow(() -> new InvalidValueException(ModelRefusal.KEY_MISSING.with(provider.display())));
        try {
            refreshModels(provider, key);
            return key().orElseThrow(
                            () -> new InvalidValueException(ModelRefusal.KEY_MISSING.with(provider.display())));
        } catch (ProviderException e) {
            if (e.failure() == ProviderFailure.KEY_REJECTED) {
                throw rejected(provider, e);
            }
            throw new ProviderUnreachableException(provider, e);
        }
    }

    /**
     * Asks the provider for the models of the key, as a check of the key does, and stores the outcome with them.
     *
     * @return the models the provider offers the key
     * @throws ProviderException when the provider refused the key or could not be asked; the outcome is stored
     */
    public List<OfferedModel> refreshModels(ProviderKind provider, ApiKey key) {
        return recorded(provider, key, () -> catalog.models(provider, key));
    }

    /** As {@link #refreshModels}, for a caller with little time: one attempt that ends after a few seconds. */
    public List<OfferedModel> refreshModelsQuickly(ProviderKind provider, ApiKey key) {
        return recorded(provider, key, () -> catalog.modelsQuickly(provider, key));
    }

    private List<OfferedModel> recorded(ProviderKind provider, ApiKey key, Supplier<List<OfferedModel>> asked) {
        try {
            List<OfferedModel> models = asked.get();
            unknownModels.log(provider, models);
            record(provider, key, KeyCheckOutcome.ACCEPTED, models);
            return models;
        } catch (ProviderException e) {
            record(
                    provider,
                    key,
                    e.failure() == ProviderFailure.KEY_REJECTED
                            ? KeyCheckOutcome.REJECTED
                            : KeyCheckOutcome.UNREACHABLE,
                    List.of());
            throw e;
        }
    }

    // A key saved while the provider was asked is not the one it answered about; the answer is dropped.
    private KeySummary record(ProviderKind provider, ApiKey key, KeyCheckOutcome outcome, List<OfferedModel> models) {
        KeyCheck check = new KeyCheck(clock.instant(), outcome);
        return KeySummary.of(OptimisticRetry.call(() -> {
            ModelKey stored = keys.find(provider)
                    .orElseThrow(() -> new InvalidValueException(ModelRefusal.KEY_MISSING.with(provider.display())));
            if (!stored.key().equals(key)) {
                return stored;
            }
            return keys.save(stored.checked(check, models));
        }));
    }

    @Override
    public void deleteKey() {
        keys.delete(provider());
    }

    private record Answer(KeyCheckOutcome outcome, List<OfferedModel> models) {}
}
