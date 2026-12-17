package io.github.akolpako.jobscrawler.domain.vacancy;

/** Why a vacancy is {@link VacancyStatus#CLOSED}. */
public enum ClosedReason {

    /** A site said the posting is gone, on every site of the vacancy. */
    TAKEN_DOWN,

    /**
     * The vacancy waited for its text, and no site showed it in its searches for {@link UnseenPeriod#DAYS} days of
     * searching. It waits for the text again when a search shows it.
     */
    UNSEEN
}
