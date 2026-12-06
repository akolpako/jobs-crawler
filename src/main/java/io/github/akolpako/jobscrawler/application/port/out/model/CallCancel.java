package io.github.akolpako.jobscrawler.application.port.out.model;

/**
 * Asked by a client of a provider before and while it waits to send a request again: a call given up meanwhile ends
 * with {@link ProviderFailure#CANCELLED} instead of waiting out the pause. A request already sent runs to its answer.
 */
@FunctionalInterface
public interface CallCancel {

    /** A call nobody gives up. */
    CallCancel NEVER = () -> false;

    boolean cancelled();
}
