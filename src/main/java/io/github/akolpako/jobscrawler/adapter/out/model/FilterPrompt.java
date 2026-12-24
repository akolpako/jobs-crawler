package io.github.akolpako.jobscrawler.adapter.out.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * The texts of a filter call: the criteria for the system prompt and the batch for the message, in JSON with the
 * fields the agent reads in {@code evaluation_next_batch}, so that the one guide fits both.
 */
final class FilterPrompt {

    private FilterPrompt() {}

    static String criteria(FilterCall call, JsonMapper json) {
        return criteria(call.batch().criteria(), call.language(), json);
    }

    /** The hard rules and notes of {@code version}, without the rules of the rating. */
    static String criteria(CriteriaVersion version, MainLanguage language, JsonMapper json) {
        Criteria criteria = version.criteria();
        return "The criteria of the user, version " + version.version() + ":\n"
                + json.writeValueAsString(new CriteriaJson(
                        criteria.hardRules().stream().map(HardRuleJson::from).toList(), criteria.notes()))
                + "\n\n" + RatingPrompt.ownTextsIn(language);
    }

    static String batch(Batch batch, JsonMapper json) {
        return "The batch to judge. Give a verdict for every vacancy and an answer for every place, then call "
                + ModelEvaluation.SUBMIT_FILTER + ".\n"
                + json.writeValueAsString(new BatchJson(
                        batch.vacancies().stream()
                                .map(vacancy -> VacancyJson.from(vacancy, batch.placesOf(vacancy)))
                                .toList(),
                        batch.places().spellings().stream()
                                .map(SpellingJson::from)
                                .toList(),
                        batch.places().known().stream().map(PlaceJson::from).toList()));
    }

    private record CriteriaJson(List<HardRuleJson> hardRules, String notes) {}

    private record HardRuleJson(
            String key,
            String label,
            @Nullable String fail,
            @Nullable String unclear,
            @Nullable String pass) {

        static HardRuleJson from(Criteria.HardRule rule) {
            return new HardRuleJson(rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass());
        }
    }

    private record BatchJson(List<VacancyJson> vacancies, List<SpellingJson> places, List<PlaceJson> knownPlaces) {}

    /** A vacancy as the filter reads it. */
    record VacancyJson(
            String id,
            @Nullable String company,
            String role,
            @Nullable String city,
            @JsonUnwrapped PromptPlaces location,
            @Nullable LocalDate postedAt,
            AttrsJson attrs,
            @Nullable String text) {

        static VacancyJson from(Vacancy vacancy, CityPlaces cityPlaces) {
            return new VacancyJson(
                    Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                    vacancy.company(),
                    vacancy.role(),
                    cityPlaces.judgedCity(vacancy.city()),
                    PromptPlaces.from(cityPlaces),
                    vacancy.postedAt(),
                    AttrsJson.from(vacancy.attrs()),
                    vacancy.text());
        }
    }

    record AttrsJson(
            @Nullable Integer salaryFrom,
            @Nullable Integer salaryTo,
            @Nullable String currency,
            @Nullable String language,
            @Nullable String workplace,
            @Nullable String employmentType) {

        static AttrsJson from(Attrs attrs) {
            return new AttrsJson(
                    attrs.salaryFrom(),
                    attrs.salaryTo(),
                    attrs.currency(),
                    attrs.language(),
                    attrs.workplace(),
                    attrs.employmentType());
        }
    }

    private record SpellingJson(
            String key,
            String raw,
            long vacancies,
            ExampleJson example,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<PromptCandidate> candidates) {

        static SpellingJson from(SpellingTask task) {
            Vacancy example = task.example();
            return new SpellingJson(
                    task.spelling().key(),
                    task.spelling().raw(),
                    task.vacancies(),
                    new ExampleJson(
                            example.role(),
                            example.company(),
                            example.sources().getFirst().source(),
                            example.city()),
                    task.candidates().stream().map(PromptCandidate::from).toList());
        }
    }

    // No id: the model answers a place under its key and could take a vacancy id here for one.
    private record ExampleJson(
            String role,
            @Nullable String company,
            String source,
            @Nullable String city) {}

    private record PlaceJson(
            String id,
            String kind,
            String name,
            @Nullable String code,
            @Nullable String parentId) {

        static PlaceJson from(Place place) {
            return new PlaceJson(
                    Objects.requireNonNull(place.id(), "a stored place has an id"),
                    place.kind().name().toLowerCase(Locale.ROOT),
                    place.name(),
                    place.code(),
                    place.parentId());
        }
    }
}
