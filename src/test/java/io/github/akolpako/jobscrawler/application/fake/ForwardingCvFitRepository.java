package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public abstract class ForwardingCvFitRepository implements CvFitRepository {

    private final CvFitRepository delegate;

    protected ForwardingCvFitRepository(CvFitRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<CvFitAdvice> find(String vacancyId) {
        return delegate.find(vacancyId);
    }

    @Override
    public CvFitAdvice save(CvFitAdvice advice) {
        return delegate.save(advice);
    }

    @Override
    public void deleteOfCv(String cvId) {
        delegate.deleteOfCv(cvId);
    }

    @Override
    public void deleteAll() {
        delegate.deleteAll();
    }

    @Override
    public long deleteOrphans(@Nullable String keep, Instant before) {
        return delegate.deleteOrphans(keep, before);
    }
}
