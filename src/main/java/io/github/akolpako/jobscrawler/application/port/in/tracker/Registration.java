package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.domain.tracker.Application;

/**
 * The application a registration stands for.
 *
 * @param existing {@code true} when the same application was stored already and is returned unchanged
 */
public record Registration(Application application, boolean existing) {}
