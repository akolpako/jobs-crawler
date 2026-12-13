package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.DuplicateLinkBody;
import io.github.akolpako.jobscrawler.application.port.in.collect.RecheckDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.VacancyComparison;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.TextChunk;
import io.github.akolpako.jobscrawler.domain.duplicate.TextComparison;
import io.github.akolpako.jobscrawler.domain.duplicate.TextOverlap;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Duplicates: the pairs of the journal, its entries, the group of a vacancy, two texts side by side and the recheck
 * of the review.
 */
@RestController
@RequestMapping("/api")
class DuplicateController {

    static final int PAGE_SIZE = 50;

    private final QueryDuplicatesUseCase duplicates;
    private final LocateVacanciesUseCase places;
    private final RecheckDuplicatesUseCase recheck;

    DuplicateController(
            QueryDuplicatesUseCase duplicates, LocateVacanciesUseCase places, RecheckDuplicatesUseCase recheck) {
        this.duplicates = duplicates;
        this.places = places;
        this.recheck = recheck;
    }

    /**
     * Compares the vacancies in the review once more by the rules of today and answers when done; 409 while a
     * collection runs. Sends no request to a site.
     */
    @PostMapping("/duplicates/recheck")
    RecheckResponse recheck() {
        return RecheckResponse.from(recheck.recheck());
    }

    /**
     * The pairs by their latest decision, newest first; {@code verdict} (repeated) keeps the pairs whose latest
     * decision has one of them, without it every pair is listed. The counts are those of all pairs, whatever the
     * verdicts asked.
     */
    @GetMapping("/duplicates")
    DuplicatePageResponse pairs(
            @KeysOf(JournalVerdict.class) @RequestParam(name = "verdict", required = false) @Nullable
                    List<String> verdicts,
            @RequestParam(defaultValue = "0") int page) {
        Set<JournalVerdict> wanted = verdicts == null
                ? Set.of()
                : verdicts.stream()
                        .map(key -> ApiKeys.parse(JournalVerdict.class, key, "verdict"))
                        .collect(Collectors.toSet());
        ResultPage<DuplicatePair> found = duplicates.pairs(wanted, Requests.paging(page, PAGE_SIZE));
        Map<String, CityPlaces> located = locate(found.items().stream()
                .flatMap(pair -> Stream.of(pair.vacancy(), pair.other()))
                .filter(Objects::nonNull)
                .toList());
        return DuplicatePageResponse.of(
                found,
                pair -> new DuplicatePairBody(
                        DecisionBody.from(pair.decision()),
                        DecisionBody.ofNullable(pair.checked()),
                        bodyOrNull(pair.vacancy(), located),
                        bodyOrNull(pair.other(), located)),
                duplicates.pairCounts());
    }

    /** The entries of the journal with the vacancy, oldest first; with {@code otherId}, those of that pair only. */
    @GetMapping("/duplicates/decisions")
    List<DecisionBody> decisions(
            @RequestParam String vacancyId, @RequestParam(required = false) @Nullable String otherId) {
        return duplicates.decisions(vacancyId, otherId).stream()
                .map(DecisionBody::from)
                .toList();
    }

    /** The group of similar vacancies of the vacancy, itself included; 404 for an unknown vacancy. */
    @GetMapping("/vacancies/{id}/related")
    RelatedResponse related(@PathVariable String id) {
        List<RelatedVacancy> group = found(() -> duplicates.related(id));
        Map<String, CityPlaces> located =
                locate(group.stream().map(RelatedVacancy::vacancy).toList());
        return new RelatedResponse(
                id,
                group.stream()
                        .map(member -> new RelatedBody(
                                body(member.vacancy(), located),
                                member.vacancy().mergedInto().orElse(null),
                                DuplicateLinkBody.from(member.vacancy().duplicateOf()),
                                DecisionBody.ofNullable(member.decision())))
                        .toList());
    }

    /**
     * The texts of the two vacancies cut into chunks: in common, their own, skipped. 404 when either is unknown, 400
     * when both are the same.
     */
    @GetMapping("/vacancies/{id}/compare/{otherId}")
    ComparisonResponse compare(@PathVariable String id, @PathVariable String otherId) {
        VacancyComparison comparison = found(() -> duplicates.compare(id, otherId));
        Map<String, CityPlaces> located = locate(List.of(comparison.vacancy(), comparison.other()));
        TextComparison texts = comparison.texts();
        TextOverlap overlap = texts.overlap();
        return new ComparisonResponse(
                side(comparison.vacancy(), located, texts.chunks()),
                side(comparison.other(), located, texts.otherChunks()),
                overlap.containment(),
                overlap.lengthRatio(),
                overlap.jaccard(),
                List.of(overlap.words(), overlap.otherWords()));
    }

    private static ComparedSideBody side(Vacancy vacancy, Map<String, CityPlaces> located, List<TextChunk> chunks) {
        return ComparedSideBody.of(body(vacancy, located), vacancy.text(), chunks);
    }

    private Map<String, CityPlaces> locate(Collection<Vacancy> vacancies) {
        return places.placesOf(vacancies.stream()
                .map(vacancy -> new VacancyCity(idOf(vacancy), vacancy.city(), vacancy.placeIds()))
                .distinct()
                .toList());
    }

    private static @Nullable DuplicateVacancyBody bodyOrNull(
            @Nullable Vacancy vacancy, Map<String, CityPlaces> located) {
        return vacancy == null ? null : body(vacancy, located);
    }

    private static DuplicateVacancyBody body(Vacancy vacancy, Map<String, CityPlaces> located) {
        return DuplicateVacancyBody.from(vacancy, located.getOrDefault(idOf(vacancy), CityPlaces.UNRECOGNISED));
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }

    private static <T> T found(Supplier<T> read) {
        try {
            return read.get();
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }
}
