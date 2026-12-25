package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.company.LinkCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.RecordSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.LegacyDocuments;
import java.util.List;

/**
 * The schema steps of this server, in order. A new step goes at the end with the next number, and {@link #LATEST}
 * moves with it; a step once released never changes, since databases already recorded its number.
 */
public final class SchemaSteps {

    /** The schema version of this server: the number of its last step, and the one archives are written with. */
    public static final int LATEST = 17;

    private SchemaSteps() {}

    public static List<SchemaStep> of(
            LegacyDocuments legacy,
            LinkCompaniesUseCase companies,
            ManageCriteriaUseCase criteria,
            RecordSpellingsUseCase spellings) {
        return List.of(
                new SchemaStep(1, "versions of documents stored before optimistic locking", legacy::addVersions),
                new SchemaStep(2, "name keys of companies", legacy::addNameKeys),
                new SchemaStep(3, "companies of vacancies stored without one", companies::linkVacancies),
                new SchemaStep(4, "scores of ratings stored before scores", criteria::scoreUnscored),
                new SchemaStep(5, "place keys of vacancies stored before places", legacy::addPlaceKeys),
                new SchemaStep(
                        6, "spellings of the cities of vacancies stored before places", spellings::recordSpellings),
                new SchemaStep(
                        7,
                        "vacancies of watched companies put in the watch group without a rating",
                        legacy::returnWatchedToRating),
                new SchemaStep(8, "none: the watch of a company applies at the first rating", () -> 0),
                new SchemaStep(9, "versions of applications stored before 6.1", legacy::addApplicationVersions),
                new SchemaStep(10, "rules of filter verdicts stored with one criterion", legacy::listFilterRules),
                new SchemaStep(11, "keys of AI providers stored in plain text", legacy::encryptModelKeys),
                new SchemaStep(12, "cities stored as the word null or undefined", legacy::dropCitiesWithoutValue),
                new SchemaStep(
                        13,
                        "the limit by money stored at the old default of 2 dollars",
                        legacy::clearOldDefaultCostLimit),
                new SchemaStep(
                        14,
                        "spellings an agent marked with a country though they name something else",
                        spellings::returnWrongCountries),
                new SchemaStep(
                        15, "the towns of Russia downloaded without their Russian names", legacy::outdateRussianTowns),
                new SchemaStep(16, "none: a spelling of a place may be stored as getting no place", () -> 0),
                new SchemaStep(
                        17, "AI settings with one tier or two models for all tasks", legacy::giveTasksTheirModels));
    }
}
