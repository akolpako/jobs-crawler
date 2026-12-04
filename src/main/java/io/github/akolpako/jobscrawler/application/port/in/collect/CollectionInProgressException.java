package io.github.akolpako.jobscrawler.application.port.in.collect;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import java.util.List;

/** A collection was requested while another one is still running. */
public class CollectionInProgressException extends LocalizedException {

    private final List<String> runIds;

    public CollectionInProgressException(List<String> runIds) {
        super(RequestRefusal.COLLECTION_IN_PROGRESS.with(String.join(", ", runIds)), null);
        this.runIds = List.copyOf(runIds);
    }

    /** Runs of the collection in progress that have not finished yet. */
    public List<String> runIds() {
        return runIds;
    }
}
