package io.github.akolpako.jobscrawler.application.port.out.place;

import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A spelling with the same key is already stored, usually just met by another instance. */
public class DuplicateAliasException extends LocalizedException {

    public DuplicateAliasException(String key, Throwable cause) {
        super(StoreRefusal.DUPLICATE_SPELLING.with(key), cause);
    }

    public DuplicateAliasException(String key) {
        super(StoreRefusal.DUPLICATE_SPELLING.with(key), null);
    }
}
