package io.github.akolpako.jobscrawler.application.port.out.config;

/** Brings documents stored by an older server to the form the store needs; the domain does not see the difference. */
public interface LegacyDocuments {

    /**
     * Gives version 0 to the documents of the versioned collections stored before optimistic locking; without it a
     * write would take them for new and insert them again.
     *
     * @return how many documents got a version
     */
    int addVersions();

    /**
     * Gives the companies stored before name keys their name key, which the unique index of companies needs.
     *
     * @return how many companies got a name key
     * @throws IllegalStateException when two companies end up with one key: the user merges them before the start
     */
    int addNameKeys();

    /**
     * Gives the vacancies stored before places the key of their city, by which the vacancies of one spelling are
     * found.
     *
     * @return how many vacancies got a key
     */
    int addPlaceKeys();

    /**
     * Sends the {@code new} vacancies that an older server put in the watch group without a rating back to
     * {@code passed}, so that the next rating rates them as any other; their filter stays. Vacancies the user
     * decided on keep that group.
     *
     * @return how many vacancies went back
     */
    int returnWatchedToRating();

    /**
     * Gives version 0 to the applications stored before they carried one; without it a write would take them for new
     * and insert them again.
     *
     * @return how many applications got a version
     */
    int addApplicationVersions();

    /**
     * Turns the one criterion and quote of the filter of vacancies stored before filters kept several rules into a
     * list: of {@code rules} for a rejection, of {@code unconfirmed} for a pass whose rejection did not count.
     *
     * @return how many vacancies changed
     */
    int listFilterRules();

    /**
     * Encrypts the keys of AI providers stored in plain text and removes the plain text.
     *
     * @return how many keys were encrypted
     * @throws IllegalStateException when the master key can be neither read nor created; the keys stay as they were
     */
    int encryptModelKeys();

    /**
     * Takes away the cities stored as the word {@code null} or {@code undefined}: from vacancies the city with its
     * key and places, the spelling of the word, and a place named so that nothing holds. A place that vacancies,
     * spellings, places or sources still use stays and is logged, for the user to rename or merge.
     *
     * @return how many documents were changed or removed
     */
    int dropCitiesWithoutValue();

    /**
     * Clears the limit by money of the AI settings stored at exactly 2 dollars, the default of older servers, so that
     * a run goes without one as a new installation does. Another amount stays: the user set it.
     *
     * @return how many settings changed
     */
    int clearOldDefaultCostLimit();

    /**
     * Marks the downloaded towns file of Russia outdated: an older server kept no Cyrillic names of its towns. The
     * towns stay until the next download of the file succeeds.
     */
    int outdateRussianTowns();

    /**
     * Gives each AI task the model it had by the tier or the pair of models an older server stored, with the level of
     * effort that model used without being told one. A key stored without settings gets those the older server worked
     * by. A key a server of this step saved is left alone: the step also runs again on a live database, after an
     * import.
     *
     * @return how many documents were changed or added
     */
    int giveTasksTheirModels();
}
