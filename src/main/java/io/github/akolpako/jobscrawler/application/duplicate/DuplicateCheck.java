package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateCandidate;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateChoice;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRules;
import io.github.akolpako.jobscrawler.domain.duplicate.PairSignals;
import io.github.akolpako.jobscrawler.domain.duplicate.Posting;
import io.github.akolpako.jobscrawler.domain.duplicate.PostingReader;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceSide;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyGroup;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds what a vacancy whose text just came is to the earlier vacancies of its company, by {@link DuplicateRules},
 * and keeps the decision in the journal of duplicates. Every vacancy of the company with a text is a candidate. A
 * candidate merged into another vacancy stands for its group: the decision is about the primary, which is closed or
 * rejected for the group, the group is on the same site when any of its postings is, and it is listed when any of its
 * postings on that site is. A candidate is left out when it is linked to the vacancy already, or when the latest word of
 * the user on the pair kept the two apart.
 */
public final class DuplicateCheck {

    private final VacancyRepository vacancies;
    private final PlaceRepository places;
    private final DuplicateDecisionRepository decisions;
    private final VacancyGroups groups;
    private final PostingReader reader;
    private final DuplicateRules rules;
    private final double threshold;

    DuplicateCheck(
            VacancyRepository vacancies,
            PlaceRepository places,
            DuplicateDecisionRepository decisions,
            Settings settings) {
        this.vacancies = vacancies;
        this.places = places;
        this.decisions = decisions;
        this.groups = new VacancyGroups(vacancies);
        this.reader = new PostingReader(settings.dedupWords());
        this.rules = new DuplicateRules(settings.dedupThreshold());
        this.threshold = settings.dedupThreshold();
    }

    /**
     * @param fetched      the vacancy with its new text, found on {@code source}
     * @param searchedFrom the start of this run of {@code source}: a vacancy seen since then is listed
     * @return the candidate with the strongest decision, a decision of {@code none} included; empty when the
     *         employer is hidden or no vacancy of the company with a text is left to compare with
     * @throws UnknownVacancyException when the primary of a candidate is not stored
     */
    public Optional<DuplicateChoice> judge(Vacancy fetched, String source, Instant searchedFrom) {
        String companyId = fetched.companyId();
        if (companyId == null) {
            return Optional.empty();
        }
        List<Vacancy> linkable = vacancies.findByCompanyId(companyId).stream()
                .filter(other -> candidate(fetched, other))
                .toList();
        if (linkable.isEmpty()) {
            return Optional.empty();
        }
        Set<String> apart = keptApart(fetched, linkable);
        List<Vacancy> others =
                linkable.stream().filter(other -> !apart.contains(other.id())).toList();
        if (others.isEmpty()) {
            return Optional.empty();
        }
        Map<String, AliasState> spellings = spellings(Stream.concat(Stream.of(fetched), others.stream()));
        PlaceTree tree = new PlaceTree(places.findAll(), List.of());
        Posting posting = posting(fetched, spellings);
        Map<String, VacancyGroup> groupsByPrimary = new HashMap<>();
        List<DuplicateCandidate> candidates = others.stream()
                .map(other -> {
                    VacancyGroup group = groupOf(other, groupsByPrimary);
                    String primaryId = Objects.requireNonNull(group.primary().id(), "stored vacancy has no id");
                    return new DuplicateCandidate(
                            primaryId,
                            PairSignals.between(posting, posting(other, spellings), tree),
                            standing(group, source, searchedFrom));
                })
                .toList();
        return rules.choose(candidates);
    }

    /** Writes the decision on {@code vacancyId} to the journal. */
    public void record(Instant at, String vacancyId, String runId, DuplicateChoice choice) {
        decisions.insert(DuplicateDecision.checked(at, vacancyId, runId, choice, threshold));
    }

    private static boolean candidate(Vacancy fetched, Vacancy other) {
        DuplicateLink link = other.duplicateOf();
        return !Objects.equals(other.id(), fetched.id())
                && other.text() != null
                && !Objects.equals(other.mergedInto().orElse(null), fetched.id())
                && (link == null || !link.vacancyId().equals(fetched.id()));
    }

    /** The ids of the candidates the user kept apart from {@code fetched}, by itself or through its primary. */
    private Set<String> keptApart(Vacancy fetched, List<Vacancy> others) {
        String id = Objects.requireNonNull(fetched.id(), "stored vacancy has no id");
        Map<String, List<String>> byKey = new HashMap<>();
        for (Vacancy other : others) {
            String otherId = Objects.requireNonNull(other.id(), "stored vacancy has no id");
            byKey.computeIfAbsent(DuplicateDecision.pairKey(id, otherId), key -> new ArrayList<>())
                    .add(otherId);
            other.mergedInto()
                    .filter(primaryId -> !primaryId.equals(id))
                    .ifPresent(primaryId -> byKey.computeIfAbsent(
                                    DuplicateDecision.pairKey(id, primaryId), key -> new ArrayList<>())
                            .add(otherId));
        }
        Map<String, DuplicateDecision> latest = new HashMap<>();
        decisions.findByPairKeys(byKey.keySet()).forEach(decision -> latest.put(decision.pairKey(), decision));
        return latest.values().stream()
                .filter(DuplicateDecision::keptApart)
                .flatMap(decision -> byKey.getOrDefault(decision.pairKey(), List.of()).stream())
                .collect(Collectors.toSet());
    }

    private VacancyGroup groupOf(Vacancy member, Map<String, VacancyGroup> known) {
        String primaryId = member.mergedInto().orElseGet(() -> Objects.requireNonNull(member.id()));
        VacancyGroup group = known.get(primaryId);
        if (group != null) {
            return group;
        }
        VacancyGroup read = groups.of(member);
        known.put(primaryId, read);
        return read;
    }

    private Map<String, AliasState> spellings(Stream<Vacancy> pair) {
        List<String> keys = pair.map(Vacancy::city)
                .flatMap(city -> PlaceKey.of(city).stream())
                .distinct()
                .toList();
        return places.findAliasesByKeys(keys).stream()
                .collect(Collectors.toMap(PlaceAlias::key, PlaceAlias::state, (one, other) -> one));
    }

    private Posting posting(Vacancy vacancy, Map<String, AliasState> spellings) {
        String city = vacancy.city();
        AliasState state = PlaceKey.of(city).map(spellings::get).orElse(null);
        return reader.read(
                vacancy.role(),
                Objects.requireNonNull(vacancy.text(), "candidate has a text"),
                PlaceSide.of(city, state));
    }

    private static CandidateStanding standing(VacancyGroup group, String source, Instant searchedFrom) {
        boolean sameSite = group.postings().anyMatch(ref -> ref.source().equals(source));
        boolean seen = group.postings()
                .anyMatch(ref -> ref.source().equals(source)
                        && !ref.gone()
                        && !ref.lastSeenAt().isBefore(searchedFrom));
        return new CandidateStanding(
                sameSite, sameSite && seen, status(group.primary().status()));
    }

    private static CandidateStanding.Status status(VacancyStatus status) {
        if (status == VacancyStatus.CLOSED) {
            return CandidateStanding.Status.CLOSED;
        }
        return status == VacancyStatus.REJECTED ? CandidateStanding.Status.REJECTED : CandidateStanding.Status.OPEN;
    }
}
