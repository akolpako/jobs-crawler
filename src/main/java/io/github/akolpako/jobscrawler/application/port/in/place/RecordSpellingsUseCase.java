package io.github.akolpako.jobscrawler.application.port.in.place;

/** Brings the vacancies stored before places to the agent, which marks their spellings. */
public interface RecordSpellingsUseCase {

    /**
     * Stores the spelling of every city of the stored vacancies that has none yet, waiting for the agent, and gives
     * the vacancies of a marked spelling its places. Safe to run on several instances at once and again.
     *
     * @return how many spellings of the vacancies were stored before
     */
    int recordSpellings();
}
