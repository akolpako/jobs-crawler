package io.github.akolpako.jobscrawler.application.config;

import java.util.Objects;
import java.util.function.IntSupplier;

/**
 * One change of stored documents that an older database needs before this server can read it. A field a document may
 * lack and that reads with a default needs no step.
 *
 * @param number the schema version the database is at after the step; steps go 1, 2, 3 without gaps
 * @param name   for the log
 * @param change idempotent: a step interrupted halfway runs again on the next start; returns how many documents it
 *               changed
 */
public record SchemaStep(int number, String name, IntSupplier change) {

    public SchemaStep {
        if (number < 1) {
            throw new IllegalArgumentException("A schema step number starts at 1, got " + number);
        }
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(change, "change");
    }
}
