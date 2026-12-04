package io.github.akolpako.jobscrawler.domain.shared;

/**
 * An exception whose text reaches the client: the adapter writes {@link #message()} in the main language, while
 * {@link Throwable#getMessage()} is English for the log.
 */
public interface Localized {

    Message message();
}
