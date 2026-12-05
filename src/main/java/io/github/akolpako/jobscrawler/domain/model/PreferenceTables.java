package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Set;

/**
 * The providers for which the server has a table of preferred models. Only for them can it choose the models
 * itself; for any other provider the user names them.
 */
public record PreferenceTables(Set<ProviderKind> providers) {

    public PreferenceTables {
        providers = Set.copyOf(providers);
    }

    /**
     * @throws InvalidValueException when the settings leave the choice to the server and it has no table of their
     *     provider
     */
    public ModelSettings check(ModelSettings settings) {
        if (settings.choice() instanceof ModelChoice.Auto && !providers.contains(settings.provider())) {
            throw new InvalidValueException(
                    ModelRefusal.AUTO_UNSUPPORTED.with(settings.provider().key()));
        }
        return settings;
    }
}
