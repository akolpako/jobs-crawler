package io.github.akolpako.jobscrawler.application.shared;

import java.time.Duration;

/**
 * Waits between requests to a source and for another instance to finish migrating the schema. Tests replace it so
 * that they never sleep.
 */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration) throws InterruptedException;
}
