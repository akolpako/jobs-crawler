package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** No criteria are saved yet: no preset with criteria was loaded and the user saved none. */
public class CriteriaNotConfiguredException extends LocalizedException {

    public CriteriaNotConfiguredException() {
        super(RequestRefusal.CRITERIA_NOT_CONFIGURED.with(), null);
    }
}
