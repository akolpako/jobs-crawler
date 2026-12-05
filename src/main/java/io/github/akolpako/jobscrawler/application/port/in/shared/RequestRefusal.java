package io.github.akolpako.jobscrawler.application.port.in.shared;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;

/** Refusals of the inbound ports: a request names what is not there or comes at the wrong time. */
public enum RequestRefusal implements MessageKey {
    UNKNOWN_VACANCY("vacancy.unknown_id"),
    UNKNOWN_SOURCE("config.unknown_source"),
    SOURCE_WITHOUT_ADAPTER("config.source_without_adapter"),
    SETTINGS_NOT_CONFIGURED("config.settings_not_configured"),
    UNKNOWN_APPLICATION("tracker.unknown_id"),
    UNKNOWN_PROPOSAL("proposal.unknown_id"),
    UNKNOWN_BATCH("evaluation.unknown_batch"),
    CRITERIA_CHANGED("evaluation.criteria_changed"),
    CRITERIA_NOT_CONFIGURED("evaluation.criteria_not_configured"),
    UNKNOWN_PLACE("place.unknown_id"),
    UNKNOWN_SPELLING("place.unknown_spelling"),
    UNKNOWN_COMPANY("company.unknown_id"),
    COLLECTION_IN_PROGRESS("collect.in_progress"),
    EVALUATION_RUNNING("evaluation.run_running");

    private final String key;

    RequestRefusal(String key) {
        this.key = key;
    }

    @Override
    public String key() {
        return key;
    }
}
