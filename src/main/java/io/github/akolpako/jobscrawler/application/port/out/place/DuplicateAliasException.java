package io.github.akolpako.jobscrawler.application.port.out.place;

/** A spelling with the same key is already stored, usually just met by another instance. */
public class DuplicateAliasException extends RuntimeException {

    public DuplicateAliasException(String key, Throwable cause) {
        super("The spelling '" + key + "' is already stored", cause);
    }

    public DuplicateAliasException(String key) {
        super("The spelling '" + key + "' is already stored");
    }
}
