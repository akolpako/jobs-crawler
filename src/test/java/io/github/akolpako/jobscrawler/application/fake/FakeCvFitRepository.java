package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public final class FakeCvFitRepository implements CvFitRepository {

    private final Map<String, CvFitAdvice> fits = new HashMap<>();

    @Override
    public synchronized Optional<CvFitAdvice> find(String vacancyId) {
        return Optional.ofNullable(fits.get(vacancyId));
    }

    @Override
    public synchronized CvFitAdvice save(CvFitAdvice advice) {
        CvFitAdvice current = fits.get(advice.vacancyId());
        Long stored = current == null ? null : current.version();
        if (!Objects.equals(stored, advice.version())) {
            throw new ConcurrentUpdateException(CvRefusal.CHANGED.with());
        }
        CvFitAdvice saved = advice.withVersion(stored == null ? 0L : stored + 1);
        fits.put(advice.vacancyId(), saved);
        return saved;
    }

    @Override
    public synchronized void deleteOfCv(String cvId) {
        fits.values().removeIf(fit -> fit.cvId().equals(cvId));
    }

    @Override
    public synchronized void deleteAll() {
        fits.clear();
    }

    @Override
    public synchronized long deleteOrphans(@Nullable String keep, Instant before) {
        int size = fits.size();
        fits.values().removeIf(fit -> fit.at().isBefore(before) && !fit.cvId().equals(keep));
        return size - fits.size();
    }
}
