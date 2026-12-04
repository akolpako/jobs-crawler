package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A submission names a batch that does not exist, belongs to the other stage or whose lease ran out. */
public class UnknownBatchException extends LocalizedException {

    public UnknownBatchException(String id) {
        super(RequestRefusal.UNKNOWN_BATCH.with(id), null);
    }
}
