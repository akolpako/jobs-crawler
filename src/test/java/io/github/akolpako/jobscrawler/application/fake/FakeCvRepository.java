package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import java.util.Objects;
import java.util.Optional;

public final class FakeCvRepository implements CvRepository {

    private Cv cv;

    @Override
    public Optional<Cv> find() {
        return Optional.ofNullable(cv);
    }

    @Override
    public Cv save(Cv changed) {
        Long stored = cv == null ? null : cv.version();
        if (!Objects.equals(stored, changed.version())) {
            throw new ConcurrentUpdateException(CvRefusal.CHANGED.with());
        }
        cv = changed.withVersion(stored == null ? 0L : stored + 1);
        return cv;
    }

    @Override
    public Cv delete(long version) {
        Cv stored = cv;
        if (stored == null || !Objects.equals(stored.version(), version)) {
            throw new ConcurrentUpdateException(CvRefusal.CHANGED.with());
        }
        cv = null;
        return stored;
    }
}
