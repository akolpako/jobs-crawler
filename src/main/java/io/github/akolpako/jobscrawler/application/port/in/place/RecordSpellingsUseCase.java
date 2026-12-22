package io.github.akolpako.jobscrawler.application.port.in.place;

/** Brings spellings of the stored vacancies to the agent, which marks them. */
public interface RecordSpellingsUseCase {

    /**
     * Stores the spelling of every city of the stored vacancies that has none yet, waiting for the agent, and gives
     * the vacancies of a marked spelling its places. Safe to run on several instances at once and again.
     *
     * @return how many spellings of the vacancies were stored before
     */
    int recordSpellings();

    /**
     * Puts the spellings an agent marked with a country, though they name something else, back to waiting for the
     * agent, and takes their places from their vacancies. Marks of the user stay. Safe to run again.
     *
     * @return how many spellings wait again
     */
    int returnWrongCountries();
}
