package io.github.akolpako.jobscrawler.application.port.out.place;

import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A place with the same code, or with the same name under the same parent, is already stored, usually just made by
 * another instance or agent. */
public class DuplicatePlaceException extends LocalizedException {

    public DuplicatePlaceException(String name, Throwable cause) {
        super(StoreRefusal.DUPLICATE_PLACE.with(name), cause);
    }

    public DuplicatePlaceException(String name) {
        super(StoreRefusal.DUPLICATE_PLACE.with(name), null);
    }
}
