package io.github.akolpako.jobscrawler.application.port.in.model;

/** What the server knows of the access to a provider. */
public enum ProviderState {
    /** Nothing is stored. */
    MISSING,
    /** A key is stored, but the master key it was encrypted with is lost: it counts as not entered. */
    UNREADABLE,
    /** The key is stored, and the provider has not answered about it yet. */
    UNCHECKED,
    /** The provider took the key when it last answered; it may have been out of reach since. */
    ACCEPTED,
    /** The provider refused the key when it last answered. */
    REJECTED
}
