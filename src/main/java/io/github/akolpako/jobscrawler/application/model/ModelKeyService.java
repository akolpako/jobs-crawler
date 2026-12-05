package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/** Keeps the key of the provider the AI settings name. The last key saved wins. */
public class ModelKeyService implements ManageModelKeyUseCase {

    private final ModelKeyRepository keys;
    private final ConfigureModelUseCase settings;
    private final ModelCatalog catalog;
    private final UnknownModelsLine unknownModels;
    private final Clock clock;

    public ModelKeyService(
            ModelKeyRepository keys,
            ConfigureModelUseCase settings,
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
        return settings.settings().provider();
    }

    @Override
    public Optional<KeySummary> key() {
        return keys.find(provider()).map(KeySummary::of);
    }

    @Override
    public KeySummary saveKey(ApiKey key) {
        ProviderKind provider = provider();
        return KeySummary.of(OptimisticRetry.call(() -> keys.save(ModelKey.replacing(
                provider,
                key,
                clock.instant(),
                keys.find(provider).map(ModelKey::version).orElse(null)))));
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
                throw new InvalidValueException(ModelRefusal.KEY_REJECTED.with(provider.display()), e);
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
        try {
            List<OfferedModel> models = catalog.models(provider, key);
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
}
