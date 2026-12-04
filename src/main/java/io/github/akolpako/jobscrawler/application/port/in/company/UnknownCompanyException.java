package io.github.akolpako.jobscrawler.application.port.in.company;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names a company that is not stored. */
public class UnknownCompanyException extends LocalizedException {

    public UnknownCompanyException(String id) {
        super(RequestRefusal.UNKNOWN_COMPANY.with(id), null);
    }
}
