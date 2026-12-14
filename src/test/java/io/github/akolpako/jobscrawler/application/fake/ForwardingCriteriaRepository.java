package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.List;
import java.util.Optional;

public abstract class ForwardingCriteriaRepository implements CriteriaRepository {

    private final CriteriaRepository delegate;

    protected ForwardingCriteriaRepository(CriteriaRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public void insert(CriteriaVersion version) {
        delegate.insert(version);
    }

    @Override
    public Optional<CriteriaVersion> findActive() {
        return delegate.findActive();
    }

    @Override
    public Optional<CriteriaVersion> findByVersion(int version) {
        return delegate.findByVersion(version);
    }

    @Override
    public List<CriteriaVersion> findAll() {
        return delegate.findAll();
    }
}
