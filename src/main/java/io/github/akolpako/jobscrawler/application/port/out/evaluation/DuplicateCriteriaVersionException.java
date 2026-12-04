package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** Another save of the criteria took the version number first. */
public class DuplicateCriteriaVersionException extends LocalizedException {

    public DuplicateCriteriaVersionException(int version, Throwable cause) {
        super(StoreRefusal.DUPLICATE_CRITERIA_VERSION.with(version), cause);
    }

    public DuplicateCriteriaVersionException(int version) {
        super(StoreRefusal.DUPLICATE_CRITERIA_VERSION.with(version), null);
    }
}
