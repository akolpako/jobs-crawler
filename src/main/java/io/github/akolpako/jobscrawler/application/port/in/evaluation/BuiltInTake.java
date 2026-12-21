package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import java.util.Objects;

/**
 * Who takes a batch for a run of the built-in evaluation and how many vacancies the money left of the run pays for.
 *
 * @param runId       the run; a record of the stage the batch opens belongs to it
 * @param mostByMoney the most vacancies the batch may hold even for one whole company; a company larger than that is
 *     not taken
 */
public record BuiltInTake(String runId, int mostByMoney) {

    public BuiltInTake {
        Objects.requireNonNull(runId, "runId");
        if (mostByMoney < 1) {
            throw new IllegalArgumentException("A batch pays for at least one vacancy: " + mostByMoney);
        }
    }

    /** A take of a run without a limit by money. */
    public static BuiltInTake unbounded(String runId) {
        return new BuiltInTake(runId, Integer.MAX_VALUE);
    }
}
