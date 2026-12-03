package io.github.akolpako.jobscrawler.application.port.in.collect;

import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;

/**
 * Compares the vacancies in the review once more with the vacancies of their company that have a text, by the rules
 * of duplicates of today, as the collection compares a vacancy whose text came. Pairs whose texts both came before
 * the rules are otherwise never compared again. Sends no request to a site.
 */
public interface RecheckDuplicatesUseCase {

    /**
     * Runs the pass under the lock of the collection, so no collection and no other pass runs meanwhile.
     *
     * @throws CollectionInProgressException  when a collection is running
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    DuplicateRecheck recheck();
}
