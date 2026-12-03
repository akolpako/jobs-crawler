package io.github.akolpako.jobscrawler.application.port.in.collect;

import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a collection covers.
 *
 * @param source  {@code null} to collect every enabled source; a source id to collect only that one, even when
 *                it is disabled
 * @param dryRun  search and filter by title only: count the cards, save no vacancy, download no text
 * @param trigger what started the collection; recorded with its runs
 */
public record CollectCommand(@Nullable String source, boolean dryRun, RunTrigger trigger) {

    /** Every enabled source, started by the user. */
    public static final CollectCommand ALL = new CollectCommand(null, false);

    public CollectCommand {
        Objects.requireNonNull(trigger, "trigger");
    }

    /** A collection the user started. */
    public CollectCommand(@Nullable String source, boolean dryRun) {
        this(source, dryRun, RunTrigger.MANUAL);
    }
}
