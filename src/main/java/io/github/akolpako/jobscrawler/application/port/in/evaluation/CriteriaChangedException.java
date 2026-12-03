package io.github.akolpako.jobscrawler.application.port.in.evaluation;

/** The criteria changed after the batch was taken. The batch is dropped and its vacancies wait for a new one. */
public class CriteriaChangedException extends RuntimeException {

    public CriteriaChangedException(String batchId, int batchVersion, int activeVersion) {
        super("Batch '" + batchId + "' was taken with criteria version " + batchVersion + ", the criteria are now at "
                + "version " + activeVersion + ": the batch is dropped, take a new one");
    }
}
