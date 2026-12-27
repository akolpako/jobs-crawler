package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.util.Arrays;

/** The plan of a user who has saved none. */
final class UnsavedPlan {

    private UnsavedPlan() {}

    /**
     * Whoever has a key already works with the models of {@link AiSettings#UNSAVED} and keeps them, also when the key
     * can no longer be read. Without one no task has a model, so a first key pays for nothing by itself.
     */
    static AiSettings of(ProviderAccessRepository keys) {
        ProviderKind provider = TaskChoice.PRESET_PROVIDER;
        boolean hasKey =
                keys.find(provider).isPresent() || keys.findUnreadable(provider).isPresent();
        return hasKey ? AiSettings.UNSAVED : AiSettings.EMPTY;
    }

    /**
     * What the stages work with: the plan of {@link #of}, and without any key the one of the presets, so that they ask
     * for a key before they ask for a model.
     */
    static AiSettings atWork(ProviderAccessRepository keys) {
        boolean anyKey = Arrays.stream(ProviderKind.values())
                .anyMatch(provider -> keys.find(provider).isPresent()
                        || keys.findUnreadable(provider).isPresent());
        return anyKey ? of(keys) : AiSettings.UNSAVED;
    }
}
