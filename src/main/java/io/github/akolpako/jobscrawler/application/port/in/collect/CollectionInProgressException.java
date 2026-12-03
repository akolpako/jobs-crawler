package io.github.akolpako.jobscrawler.application.port.in.collect;

import java.util.List;

/** A collection was requested while another one is still running. */
public class CollectionInProgressException extends RuntimeException {

    private final List<String> runIds;

    public CollectionInProgressException(List<String> runIds) {
        super("A collection is already running: runs " + String.join(", ", runIds));
        this.runIds = List.copyOf(runIds);
    }

    /** Runs of the collection in progress that have not finished yet. */
    public List<String> runIds() {
        return runIds;
    }
}
