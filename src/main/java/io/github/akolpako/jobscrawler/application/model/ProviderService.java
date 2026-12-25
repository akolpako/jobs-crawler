package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ManageProvidersUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderInUseException;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;

/** Sets up, checks and deletes the providers, and answers each as the options of the plan show it. */
public class ProviderService implements ManageProvidersUseCase {

    private final ModelKeyService keyModels;
    private final ModelOptionsService options;
    private final ModelSettingsRepository settings;
    private final ProviderAccessRepository keys;

    public ProviderService(
            ModelKeyService keyModels,
            ModelOptionsService options,
            ModelSettingsRepository settings,
            ProviderAccessRepository keys) {
        this.keyModels = keyModels;
        this.options = options;
        this.settings = settings;
        this.keys = keys;
    }

    @Override
    public ProviderOption save(ProviderKind provider, ProviderAccess access) {
        keyModels.save(provider, access, UnsavedPlan.of(keys));
        return options.provider(provider);
    }

    @Override
    public ProviderOption check(ProviderKind provider) {
        keyModels.check(provider);
        return options.provider(provider);
    }

    // The tasks are freed first: when the server dies in between, a key nobody uses is left, not a task without one.
    @Override
    public void delete(ProviderKind provider, boolean release) {
        if (release) {
            free(provider);
        } else {
            requireUnused(provider);
        }
        keys.delete(provider);
    }

    private void requireUnused(ProviderKind provider) {
        List<AiTask> tasks =
                settings.find().map(saved -> saved.tasksOf(provider)).orElse(List.of());
        if (!tasks.isEmpty()) {
            throw new ProviderInUseException(provider, tasks);
        }
    }

    private void free(ProviderKind provider) {
        OptimisticRetry.run(() -> settings.find()
                .filter(saved -> !saved.tasksOf(provider).isEmpty())
                .ifPresent(saved -> settings.save(saved.without(provider))));
    }
}
