package io.github.akolpako.jobscrawler.application.port.out.shared;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;

/** Refusals of the store: what is to be written is there already, or changed since it was read. */
public enum StoreRefusal implements MessageKey {
    DUPLICATE_VACANCY("vacancy.duplicate"),
    DUPLICATE_APPLICATION_TO_VACANCY("tracker.duplicate_for_vacancy"),
    DUPLICATE_APPLICATION("tracker.duplicate"),
    DUPLICATE_PROPOSAL("proposal.duplicate"),
    DUPLICATE_CRITERIA_VERSION("evaluation.duplicate_criteria_version"),
    DUPLICATE_RUN("run.duplicate"),
    DUPLICATE_RUN_OF_SOURCE("run.duplicate_of_source"),
    DUPLICATE_PLACE("place.duplicate"),
    DUPLICATE_SPELLING("place.duplicate_spelling"),
    DUPLICATE_COMPANY("company.duplicate"),
    VACANCY_CHANGED("update.vacancy"),
    COMPANY_CHANGED("update.company"),
    PLACE_CHANGED("update.place"),
    SPELLING_CHANGED("update.spelling"),
    APPLICATION_CHANGED("update.application"),
    PROPOSAL_CHANGED("update.proposal"),
    RUN_CHANGED("update.run"),
    TOWNS_CHANGED("update.towns"),
    SETTINGS_CHANGED("update.settings"),
    MODEL_SETTINGS_CHANGED("update.model_settings"),
    MODEL_SETTINGS_STORED("update.model_settings_stored"),
    MODEL_KEY_CHANGED("update.model_key"),
    MODEL_KEY_STORED("update.model_key_stored"),
    SOURCE_CHANGED("update.source"),
    SOURCE_STORED("update.source_stored"),
    TOWNS_STORED("update.towns_stored"),
    SETTINGS_STORED("update.settings_stored"),
    SETTINGS_UNVERSIONED("update.settings_unversioned"),
    SOURCE_UNVERSIONED("update.source_unversioned"),
    CRITERIA_NOT_ACTIVE("update.criteria_not_active"),
    CRITERIA_SAVED_FIRST("update.criteria_saved_first");

    private final String key;

    StoreRefusal(String key) {
        this.key = key;
    }

    @Override
    public String key() {
        return key;
    }
}
