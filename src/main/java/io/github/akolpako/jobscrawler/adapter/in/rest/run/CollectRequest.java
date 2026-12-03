package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import org.jspecify.annotations.Nullable;

/**
 * @param source {@code null} or absent to collect every enabled source; a source id to collect only that one
 * @param dryRun {@code null} or absent for a real collection
 */
record CollectRequest(@Nullable String source, @Nullable Boolean dryRun) {

    CollectCommand toCommand() {
        String only = source == null || source.isBlank() ? null : source;
        return new CollectCommand(only, Boolean.TRUE.equals(dryRun));
    }
}
