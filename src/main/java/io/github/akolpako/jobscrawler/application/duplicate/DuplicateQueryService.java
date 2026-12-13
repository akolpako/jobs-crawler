package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.VacancyComparison;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRefusal;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.TextComparison;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** Reads the journal of duplicates with the vacancies it names, the groups of similar vacancies and their texts. */
public class DuplicateQueryService implements QueryDuplicatesUseCase {

    private static final Comparator<Vacancy> EARLIEST_FIRST =
            Comparator.comparing(Vacancy::discoveredAt).thenComparing(DuplicateQueryService::idOf);

    private final VacancyRepository vacancies;
    private final DuplicateDecisionRepository decisions;

    public DuplicateQueryService(VacancyRepository vacancies, DuplicateDecisionRepository decisions) {
        this.vacancies = vacancies;
        this.decisions = decisions;
    }

    @Override
    public ResultPage<DuplicatePair> pairs(Set<JournalVerdict> verdicts, Paging paging) {
        ResultPage<DuplicateDecision> latest = decisions.findLatestOfPairs(verdicts, paging);
        Map<String, DuplicateDecision> checked = latestByPair(
                decisions
                        .findByPairKeys(latest.items().stream()
                                .map(DuplicateDecision::pairKey)
                                .toList())
                        .stream()
                        .filter(decision -> decision.by() == Actor.SYSTEM));
        Map<String, Vacancy> named = vacancies
                .findByIds(latest.items().stream()
                        .flatMap(decision -> Stream.of(decision.vacancyId(), decision.otherId()))
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(DuplicateQueryService::idOf, Function.identity()));
        return new ResultPage<>(
                latest.items().stream()
                        .map(decision -> new DuplicatePair(
                                decision,
                                checked.get(decision.pairKey()),
                                named.get(decision.vacancyId()),
                                named.get(decision.otherId())))
                        .toList(),
                latest.paging(),
                latest.total());
    }

    @Override
    public Map<JournalVerdict, Long> pairCounts() {
        return decisions.countLatestOfPairs();
    }

    @Override
    public List<DuplicateDecision> decisions(String vacancyId, @Nullable String otherId) {
        if (otherId == null) {
            return decisions.findByVacancy(vacancyId);
        }
        return decisions.findByPairKeys(List.of(DuplicateDecision.pairKey(vacancyId, otherId)));
    }

    @Override
    public List<RelatedVacancy> related(String vacancyId) {
        List<Vacancy> group = groupOf(read(vacancyId));
        Map<String, DuplicateDecision> latest =
                latestByPair(decisions
                        .findByPairKeys(group.stream()
                                .map(DuplicateQueryService::tieKey)
                                .filter(Objects::nonNull)
                                .toList())
                        .stream());
        return group.stream()
                .sorted(EARLIEST_FIRST)
                .map(member -> {
                    String key = tieKey(member);
                    return new RelatedVacancy(member, key == null ? null : latest.get(key));
                })
                .toList();
    }

    @Override
    public VacancyComparison compare(String vacancyId, String otherId) {
        if (vacancyId.equals(otherId)) {
            throw new InvalidValueException(DuplicateRefusal.SELF_COMPARE.with(vacancyId));
        }
        Vacancy vacancy = read(vacancyId);
        Vacancy other = read(otherId);
        return new VacancyComparison(vacancy, other, TextComparison.of(textOf(vacancy), textOf(other)));
    }

    private List<Vacancy> groupOf(Vacancy start) {
        Map<String, Vacancy> reached = new LinkedHashMap<>();
        Deque<Vacancy> next = new ArrayDeque<>(List.of(start));
        while (!next.isEmpty()) {
            Vacancy vacancy = next.removeFirst();
            String id = idOf(vacancy);
            if (reached.putIfAbsent(id, vacancy) != null) {
                continue;
            }
            neighbours(vacancy)
                    .filter(neighbour -> !reached.containsKey(idOf(neighbour)))
                    .forEach(next::addLast);
        }
        return List.copyOf(reached.values());
    }

    private Stream<Vacancy> neighbours(Vacancy vacancy) {
        String id = idOf(vacancy);
        List<String> ties = Stream.concat(
                        vacancy.mergedInto().stream(),
                        Stream.ofNullable(vacancy.duplicateOf()).map(link -> link.vacancyId()))
                .toList();
        return Stream.of(vacancies.findByIds(ties), vacancies.findMergedInto(id), vacancies.findLinkedTo(id))
                .flatMap(List::stream);
    }

    private static @Nullable String tieKey(Vacancy member) {
        String id = idOf(member);
        String primary = member.mergedInto().orElse(null);
        if (primary != null) {
            return DuplicateDecision.pairKey(id, primary);
        }
        var link = member.duplicateOf();
        return link == null ? null : DuplicateDecision.pairKey(id, link.vacancyId());
    }

    private static Map<String, DuplicateDecision> latestByPair(Stream<DuplicateDecision> oldestFirst) {
        Map<String, DuplicateDecision> latest = new HashMap<>();
        oldestFirst.forEach(decision -> latest.put(decision.pairKey(), decision));
        return latest;
    }

    private static String textOf(Vacancy vacancy) {
        String text = vacancy.text();
        return text == null ? "" : text;
    }

    private Vacancy read(String id) {
        return vacancies.findById(id).orElseThrow(() -> new UnknownVacancyException(id));
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }
}
