package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.PageResponse;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.EvaluationWords;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vacancies: the lists of the Collect and Evaluate screens and the search, the card, and the user's
 * decisions.
 */
@RestController
@RequestMapping("/api/vacancies")
class VacancyController {

    static final int PAGE_SIZE = 50;

    private final QueryVacanciesUseCase vacancies;
    private final DecideUseCase decide;
    private final MergeDuplicatesUseCase duplicates;
    private final LocateVacanciesUseCase places;
    private final QueryCompaniesUseCase companies;

    VacancyController(
            QueryVacanciesUseCase vacancies,
            DecideUseCase decide,
            MergeDuplicatesUseCase duplicates,
            LocateVacanciesUseCase places,
            QueryCompaniesUseCase companies) {
        this.vacancies = vacancies;
        this.decide = decide;
        this.duplicates = duplicates;
        this.places = places;
        this.companies = companies;
    }

    /** Vacancies in every status, the rejected ones included; newest posting first. */
    @GetMapping
    PageResponse<VacancySummaryResponse> search(
            VacancySearchParams params, @RequestParam(defaultValue = "0") int page) {
        return summaries(vacancies.search(params.toSearch(), Requests.paging(page, PAGE_SIZE)));
    }

    /**
     * The vacancies the employer closed in the last 30 days while the user had shortlisted them, the agent was
     * preparing their application or it was ready; the latest closed first.
     */
    @GetMapping("/closed")
    PageResponse<VacancySummaryResponse> closedInPreparation(@RequestParam(defaultValue = "0") int page) {
        return summaries(vacancies.closedInPreparation(Requests.paging(page, PAGE_SIZE)));
    }

    private PageResponse<VacancySummaryResponse> summaries(ResultPage<VacancySummary> found) {
        Map<String, CityPlaces> located = places.placesOf(found.items().stream()
                .map(vacancy -> new VacancyCity(vacancy.id(), vacancy.city(), vacancy.placeIds()))
                .toList());
        Map<String, EvaluationWords> words = vacancies.wordsOf(found.items());
        ShownCompanies shown =
                ShownCompanies.of(companies, found.items().stream().map(VacancySummary::companyId));
        return PageResponse.of(
                found,
                vacancy -> VacancySummaryResponse.from(
                        vacancy,
                        located.getOrDefault(vacancy.id(), CityPlaces.UNRECOGNISED),
                        Objects.requireNonNull(words.get(vacancy.id()), "every listed vacancy has its words"),
                        shown));
    }

    /** The vacancy with its text, evaluation, notes and history. */
    @GetMapping("/{id}")
    VacancyDetailResponse get(@PathVariable String id) {
        return vacancies
                .find(id)
                .map(this::detail)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_VACANCY.with(id)));
    }

    /**
     * The user's decision: {@code shortlisted}, {@code rejected} with the key of a reject reason, {@code applied}
     * (today, the details are changed in the application) or {@code fetched} to return a filtered one to the hard
     * filters. Answers the vacancy as stored; 409 when its status does not allow the change.
     */
    @PatchMapping("/{id}/status")
    VacancyDetailResponse setStatus(@PathVariable String id, @RequestBody VacancyStatusRequest request) {
        Decision decision = request.toDecision();
        return detail(change(id, () -> decide.decide(id, decision, Actor.USER)));
    }

    /**
     * Puts a rated {@code new} vacancy on the watch list: the review shows it there instead of its band. Answers the
     * vacancy as stored; 409 when it is not {@code new}.
     */
    @PutMapping("/{id}/watch")
    VacancyDetailResponse watch(@PathVariable String id) {
        return detail(change(id, () -> decide.watch(id, true)));
    }

    /** Takes a rated {@code new} vacancy off the watch list, back to its band; 409 when it is not {@code new}. */
    @DeleteMapping("/{id}/watch")
    VacancyDetailResponse unwatch(@PathVariable String id) {
        return detail(change(id, () -> decide.watch(id, false)));
    }

    /** Adds the user's note; the status does not change. Answers the vacancy as stored. */
    @PostMapping("/{id}/decisions")
    @ResponseStatus(HttpStatus.CREATED)
    VacancyDetailResponse addNote(@PathVariable String id, @RequestBody VacancyNoteRequest request) {
        String text = Requests.required(request.text(), "text");
        return detail(change(id, () -> decide.addNote(id, text)));
    }

    /**
     * Merges the vacancy into {@code into}, or into the vacancy it is linked to without a body: it stays, merged into
     * that vacancy's primary. Answers the primary; 400 without a vacancy to merge into, 409 when the user works on
     * this one.
     */
    @PostMapping("/{id}/merge")
    VacancyDetailResponse merge(
            @PathVariable String id, @RequestBody(required = false) @Nullable VacancyMergeRequest request) {
        String into = request == null ? null : request.into();
        return detail(change(id, () -> duplicates.merge(id, into, Actor.USER)));
    }

    /** Splits a merged vacancy off its primary and returns it to the evaluation; 409 when it is not merged. */
    @PostMapping("/{id}/split")
    VacancyDetailResponse split(@PathVariable String id) {
        return detail(change(id, () -> duplicates.split(id, Actor.USER)));
    }

    /** The vacancy is not a duplicate of the one it is linked to: the link goes. 409 when it is linked to none. */
    @DeleteMapping("/{id}/duplicate")
    VacancyDetailResponse notDuplicate(@PathVariable String id) {
        return detail(change(id, () -> duplicates.notDuplicate(id, Actor.USER)));
    }

    private VacancyDetailResponse detail(Vacancy vacancy) {
        String id = Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
        Map<String, CityPlaces> located =
                places.placesOf(List.of(new VacancyCity(id, vacancy.city(), vacancy.placeIds())));
        return VacancyDetailResponse.from(
                vacancy,
                located.getOrDefault(id, CityPlaces.UNRECOGNISED),
                ShownCompanies.of(companies, Stream.of(vacancy.companyId())));
    }

    private static Vacancy change(String id, Supplier<Vacancy> change) {
        try {
            return change.get();
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }
}
