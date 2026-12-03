package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.DuplicateCriteriaVersionException;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

public final class FakeCriteriaRepository implements CriteriaRepository {

    private final TreeMap<Integer, CriteriaVersion> versions = new TreeMap<>();

    @Override
    public void insert(CriteriaVersion version) {
        if (versions.containsKey(version.version())) {
            throw new DuplicateCriteriaVersionException(version.version());
        }
        versions.put(version.version(), version);
    }

    @Override
    public Optional<CriteriaVersion> findActive() {
        return versions.isEmpty()
                ? Optional.empty()
                : Optional.of(versions.lastEntry().getValue());
    }

    @Override
    public Optional<CriteriaVersion> findByVersion(int version) {
        return Optional.ofNullable(versions.get(version));
    }

    @Override
    public List<CriteriaVersion> findAll() {
        return List.copyOf(versions.descendingMap().values());
    }
}
