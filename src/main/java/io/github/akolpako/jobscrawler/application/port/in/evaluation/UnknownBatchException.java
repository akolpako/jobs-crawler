package io.github.akolpako.jobscrawler.application.port.in.evaluation;

/** A submission names a batch that does not exist, belongs to the other stage or whose lease ran out. */
public class UnknownBatchException extends RuntimeException {

    public UnknownBatchException(String batchId) {
        super("Batch '" + batchId + "' is unknown, of the other stage or its lease ran out: take a new batch");
    }
}
