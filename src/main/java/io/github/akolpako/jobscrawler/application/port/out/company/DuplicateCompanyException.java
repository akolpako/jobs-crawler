package io.github.akolpako.jobscrawler.application.port.out.company;

import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A company with the same name key is already stored, usually just created by another instance. */
public class DuplicateCompanyException extends LocalizedException {

    public DuplicateCompanyException(String name, Throwable cause) {
        super(StoreRefusal.DUPLICATE_COMPANY.with(name), cause);
    }

    public DuplicateCompanyException(String name) {
        super(StoreRefusal.DUPLICATE_COMPANY.with(name), null);
    }
}
