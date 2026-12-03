package io.github.akolpako.jobscrawler.application.port.in.place;

import java.util.List;

/** The places and the spellings that wait for the user. */
public interface QueryPlacesUseCase {

    PlaceOverview overview();

    /** The spellings the agent was unsure about or found ambiguous, by key; those waiting for the agent are left out. */
    List<SpellingEntry> unresolved();
}
