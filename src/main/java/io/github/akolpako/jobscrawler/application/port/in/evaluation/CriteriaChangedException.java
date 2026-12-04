package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** The criteria changed after the batch was taken. The batch is dropped and its vacancies wait for a new one. */
public class CriteriaChangedException extends LocalizedException {

    public CriteriaChangedException(String batchId, int batchVersion, int activeVersion) {
        super(RequestRefusal.CRITERIA_CHANGED.with(batchId, batchVersion, activeVersion), null);
    }
}
