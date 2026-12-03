package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.Settings;

/** Builds the check for duplicates of one collection run, with the settings the run started with. */
public final class DuplicateChecks {

    private final VacancyRepository vacancies;
    private final PlaceRepository places;
    private final DuplicateDecisionRepository decisions;

    public DuplicateChecks(VacancyRepository vacancies, PlaceRepository places, DuplicateDecisionRepository decisions) {
        this.vacancies = vacancies;
        this.places = places;
        this.decisions = decisions;
    }

    public DuplicateCheck check(Settings settings) {
        return new DuplicateCheck(vacancies, places, decisions, settings);
    }
}
