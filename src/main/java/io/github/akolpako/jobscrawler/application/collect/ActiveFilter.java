package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The active criteria of one step, and whether an older version filters cards as they do: a mark of the card under
 * such a version still holds. Each version is read once.
 */
final class ActiveFilter {

    private final CriteriaRepository criteria;
    private final CriteriaVersion active;
    private final Map<Integer, Boolean> sameFilter = new HashMap<>();

    private ActiveFilter(CriteriaRepository criteria, CriteriaVersion active) {
        this.criteria = criteria;
        this.active = active;
    }

    /** Empty while no criteria are stored. */
    static Optional<ActiveFilter> read(CriteriaRepository criteria) {
        return criteria.findActive().map(active -> new ActiveFilter(criteria, active));
    }

    CriteriaVersion active() {
        return active;
    }

    boolean filtersAs(int version) {
        return sameFilter.computeIfAbsent(version, this::sameAsActive);
    }

    private boolean sameAsActive(int version) {
        return version == active.version()
                || criteria.findByVersion(version)
                        .filter(older -> older.criteria().sameFilterAs(active.criteria()))
                        .isPresent();
    }
}
