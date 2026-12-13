package io.github.akolpako.jobscrawler.application.port.out.duplicate;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The journal of duplicates: entries are added and never changed. */
public interface DuplicateDecisionRepository {

    void insert(DuplicateDecision decision);

    /** The entries with vacancy {@code vacancyId} on either side of the pair, oldest first. */
    List<DuplicateDecision> findByVacancy(String vacancyId);

    /** The entries of the pairs with these {@link DuplicateDecision#pairKey() keys}, oldest first. */
    List<DuplicateDecision> findByPairKeys(Collection<String> pairKeys);

    /**
     * The latest entry of every pair, newest first. The verdict is that of the latest entry: a pair the server found
     * doubtful and the user merged later is a merged one.
     *
     * @param verdicts the verdicts of the latest entries to list; empty for all
     */
    ResultPage<DuplicateDecision> findLatestOfPairs(Set<JournalVerdict> verdicts, Paging paging);

    /** The number of pairs by the verdict of their latest entry; a verdict no pair has is left out. */
    Map<JournalVerdict, Long> countLatestOfPairs();
}
