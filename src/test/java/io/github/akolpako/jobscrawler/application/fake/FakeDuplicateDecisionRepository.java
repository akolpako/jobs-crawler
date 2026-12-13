package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The journal of duplicates in memory; {@link #all()} lists every entry in the order written. */
public final class FakeDuplicateDecisionRepository implements DuplicateDecisionRepository {

    private final List<DuplicateDecision> decisions = new ArrayList<>();

    @Override
    public synchronized void insert(DuplicateDecision decision) {
        decisions.add(decision);
    }

    @Override
    public synchronized List<DuplicateDecision> findByVacancy(String vacancyId) {
        return decisions.stream()
                .filter(decision -> decision.vacancyId().equals(vacancyId)
                        || decision.otherId().equals(vacancyId))
                .sorted(Comparator.comparing(DuplicateDecision::at))
                .toList();
    }

    @Override
    public synchronized List<DuplicateDecision> findByPairKeys(Collection<String> pairKeys) {
        return decisions.stream()
                .filter(decision -> pairKeys.contains(decision.pairKey()))
                .sorted(Comparator.comparing(DuplicateDecision::at))
                .toList();
    }

    @Override
    public synchronized ResultPage<DuplicateDecision> findLatestOfPairs(Set<JournalVerdict> verdicts, Paging paging) {
        List<DuplicateDecision> listed = latestOfPairs().stream()
                .filter(decision -> verdicts.isEmpty() || verdicts.contains(decision.verdict()))
                .sorted(Comparator.comparing(DuplicateDecision::at).reversed())
                .toList();
        List<DuplicateDecision> page =
                listed.stream().skip(paging.offset()).limit(paging.size()).toList();
        return new ResultPage<>(page, paging, listed.size());
    }

    @Override
    public synchronized Map<JournalVerdict, Long> countLatestOfPairs() {
        return latestOfPairs().stream()
                .collect(Collectors.groupingBy(DuplicateDecision::verdict, Collectors.counting()));
    }

    private Collection<DuplicateDecision> latestOfPairs() {
        Map<String, DuplicateDecision> latest = new LinkedHashMap<>();
        decisions.stream()
                .sorted(Comparator.comparing(DuplicateDecision::at))
                .forEach(decision -> latest.put(decision.pairKey(), decision));
        return latest.values();
    }

    public synchronized List<DuplicateDecision> all() {
        return List.copyOf(decisions);
    }
}
