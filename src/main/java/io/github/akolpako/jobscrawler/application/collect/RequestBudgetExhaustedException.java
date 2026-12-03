package io.github.akolpako.jobscrawler.application.collect;

import java.time.LocalDate;

/**
 * The source's daily request budget is spent. Not a {@code SourceException}: it stops the whole run, not one text.
 */
final class RequestBudgetExhaustedException extends RuntimeException {

    RequestBudgetExhaustedException(String source, LocalDate day, int limit) {
        super("The daily request budget of '" + source + "' is spent: " + limit + " requests on " + day
                + " (limits.requestsPerDay), the source waits until the next day");
    }
}
