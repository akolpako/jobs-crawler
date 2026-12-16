package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import org.jspecify.annotations.Nullable;

/**
 * @param source {@code null} or absent to collect every enabled source; a source id to collect only that one
 * @param dryRun {@code null} or absent for a real collection
 * @param force  {@code true} to collect a source although it is paused by its minimum interval or after blocks;
 *               {@code null} or absent to skip such a source
 */
record CollectRequest(
        @Nullable String source,
        @Nullable Boolean dryRun,
        @Nullable Boolean force) {

    CollectCommand toCommand() {
        String only = source == null || source.isBlank() ? null : source;
        return new CollectCommand(only, Boolean.TRUE.equals(dryRun), RunTrigger.MANUAL, Boolean.TRUE.equals(force));
    }
}
