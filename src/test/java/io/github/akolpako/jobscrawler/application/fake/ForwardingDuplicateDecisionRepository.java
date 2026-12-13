package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class ForwardingDuplicateDecisionRepository implements DuplicateDecisionRepository {

    private final DuplicateDecisionRepository delegate;

    protected ForwardingDuplicateDecisionRepository(DuplicateDecisionRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public void insert(DuplicateDecision decision) {
        delegate.insert(decision);
    }

    @Override
    public List<DuplicateDecision> findByVacancy(String vacancyId) {
        return delegate.findByVacancy(vacancyId);
    }

    @Override
    public List<DuplicateDecision> findByPairKeys(Collection<String> pairKeys) {
        return delegate.findByPairKeys(pairKeys);
    }

    @Override
    public ResultPage<DuplicateDecision> findLatestOfPairs(Set<JournalVerdict> verdicts, Paging paging) {
        return delegate.findLatestOfPairs(verdicts, paging);
    }

    @Override
    public Map<JournalVerdict, Long> countLatestOfPairs() {
        return delegate.countLatestOfPairs();
    }
}
