package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Clock;
import java.util.Optional;

/** Keeps the key of the provider the AI settings name. The last key saved wins. */
public class ModelKeyService implements ManageModelKeyUseCase {

    private final ModelKeyRepository keys;
    private final ConfigureModelUseCase settings;
    private final Clock clock;

    public ModelKeyService(ModelKeyRepository keys, ConfigureModelUseCase settings, Clock clock) {
        this.keys = keys;
        this.settings = settings;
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
    public void deleteKey() {
        keys.delete(provider());
    }
}
