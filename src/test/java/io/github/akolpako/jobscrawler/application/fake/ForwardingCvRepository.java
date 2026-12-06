package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.Optional;

public abstract class ForwardingCvRepository implements CvRepository {

    private final CvRepository delegate;

    protected ForwardingCvRepository(CvRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<Cv> find() {
        return delegate.find();
    }

    @Override
    public Cv save(Cv cv) {
        return delegate.save(cv);
    }

    @Override
    public Cv delete(long version) {
        return delegate.delete(version);
    }
}
