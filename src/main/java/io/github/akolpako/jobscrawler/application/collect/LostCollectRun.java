package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;

/**
 * The run's own record was changed by another instance, which took the collect lock and closed the run as
 * interrupted. Any other conflict is an error of the run like the rest.
 */
final class LostCollectRun extends RuntimeException {

    LostCollectRun(ConcurrentUpdateException cause) {
        super(cause.getMessage(), cause);
    }
}
