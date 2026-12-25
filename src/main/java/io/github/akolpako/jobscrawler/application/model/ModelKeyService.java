package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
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
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the keys of the providers; the calls without a provider are about the one the AI settings name. A new key is
 * written once, after the provider answered about it and together with that answer; no write waits on the provider, and
 * of two writes the later one wins.
 */
public class ModelKeyService implements ManageModelKeyUseCase {

    private static final Logger log = LoggerFactory.getLogger(ModelKeyService.class);

    private final ProviderAccessRepository keys;
    private final ModelSettingsRepository settings;
    private final ModelCatalog catalog;
    private final UnknownModelsLine unknownModels;
    private final Clock clock;

    public ModelKeyService(
            ProviderAccessRepository keys,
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
        return save(provider(), ProviderAccess.of(key), AiSettings.UNSAVED);
    }

    /**
     * Stores the access unless the provider refuses it, as {@link #saveKey} does.
     *
     * @param firstPlan stored with the key while no plan is saved; from then on it is the plan of the user
     * @throws InvalidValueException when the provider refused the key; what was stored before stays
     */
    public KeySummary save(ProviderKind provider, ProviderAccess access, AiSettings firstPlan) {
        Answer answer = askAboutNewKey(provider, access);
        Instant now = clock.instant();
        KeyCheck check = new KeyCheck(now, answer.outcome());
        keepPlan(provider, firstPlan);
        return KeySummary.of(OptimisticRetry.call(() -> keys.save(ModelKey.replacing(
                        provider,
                        access,
                        now,
                        keys.find(provider).map(ModelKey::version).orElse(null))
                .checked(check, answer.models()))));
    }

    // The models of a preset are those of one provider, so the key of another does not bring a plan.
    private void keepPlan(ProviderKind provider, AiSettings firstPlan) {
        if (provider != TaskChoice.PRESET_PROVIDER || settings.find().isPresent()) {
            return;
        }
        try {
            settings.save(firstPlan);
        } catch (ConcurrentUpdateException e) {
            log.debug("The plan was saved meanwhile", e);
        }
    }

    // Someone waits at the form, so the provider is asked quickly; only its refusal keeps the key out of the store.
    private Answer askAboutNewKey(ProviderKind provider, ProviderAccess access) {
        try {
            List<OfferedModel> models = catalog.modelsQuickly(provider, access);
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
        return check(provider());
    }

    /**
     * Asks the provider about its stored key, as {@link #checkKey} does.
     *
     * @throws InvalidValueException when there is no key or the provider refused it
     * @throws ProviderUnreachableException when the provider could not be asked
     */
    public KeySummary check(ProviderKind provider) {
        ProviderAccess access = keys.find(provider).map(ModelKey::access).orElseThrow(() -> missing(provider));
        try {
            refreshModels(provider, access);
            return keys.find(provider).map(KeySummary::of).orElseThrow(() -> missing(provider));
        } catch (ProviderException e) {
            if (e.failure() == ProviderFailure.KEY_REJECTED) {
                throw rejected(provider, e);
            }
            throw new ProviderUnreachableException(provider, e);
        }
    }

    private static InvalidValueException missing(ProviderKind provider) {
        return new InvalidValueException(ModelRefusal.KEY_MISSING.with(provider.display()));
    }

    /**
     * Asks the provider for the models of the key, as a check of the key does, and stores the outcome with them.
     *
     * @return the models the provider offers the key
     * @throws ProviderException when the provider refused the key or could not be asked; the outcome is stored
     */
    public List<OfferedModel> refreshModels(ProviderKind provider, ProviderAccess access) {
        return recorded(provider, access, () -> catalog.models(provider, access));
    }

    /** As {@link #refreshModels}, for a caller with little time: one attempt that ends after a few seconds. */
    public List<OfferedModel> refreshModelsQuickly(ProviderKind provider, ProviderAccess access) {
        return recorded(provider, access, () -> catalog.modelsQuickly(provider, access));
    }

    private List<OfferedModel> recorded(
            ProviderKind provider, ProviderAccess access, Supplier<List<OfferedModel>> asked) {
        try {
            List<OfferedModel> models = asked.get();
            unknownModels.log(provider, models);
            record(provider, access, KeyCheckOutcome.ACCEPTED, models);
            return models;
        } catch (ProviderException e) {
            record(
                    provider,
                    access,
                    e.failure() == ProviderFailure.KEY_REJECTED
                            ? KeyCheckOutcome.REJECTED
                            : KeyCheckOutcome.UNREACHABLE,
                    List.of());
            throw e;
        }
    }

    // The answer is dropped when it is not about the stored key any more: another one was saved, or it was deleted.
    // A run that holds the deleted key goes on with it.
    private void record(
            ProviderKind provider, ProviderAccess access, KeyCheckOutcome outcome, List<OfferedModel> models) {
        KeyCheck check = new KeyCheck(clock.instant(), outcome);
        OptimisticRetry.run(() -> keys.find(provider)
                .filter(stored -> stored.access().equals(access))
                .ifPresent(stored -> keys.save(stored.checked(check, models))));
    }

    @Override
    public void deleteKey() {
        keys.delete(provider());
    }

    private record Answer(KeyCheckOutcome outcome, List<OfferedModel> models) {}
}
