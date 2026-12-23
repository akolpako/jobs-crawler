package io.github.akolpako.jobscrawler.application.port.in.place;

import java.util.List;

/** The places and the spellings that wait for the user. */
public interface QueryPlacesUseCase {

    PlaceOverview overview();

    /**
     * The spellings the agent was unsure about or found ambiguous and those whose mark the user took off, by key; new
     * ones waiting for the agent are left out.
     */
    List<SpellingEntry> unresolved();

    /** The spellings the user decided get no place, by key. */
    List<SpellingEntry> withoutPlace();
}
