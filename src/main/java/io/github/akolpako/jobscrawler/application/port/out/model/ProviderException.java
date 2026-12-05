package io.github.akolpako.jobscrawler.application.port.out.model;

import java.util.Objects;

/**
 * A provider gave no answer. The message is English for the log and names the status, the type of the provider's
 * error and the id of the request, and the provider's own message only for {@link ProviderFailure#REJECTED_REQUEST};
 * never the key.
 */
public class ProviderException extends RuntimeException {

    private final ProviderFailure failure;

    public ProviderException(ProviderFailure failure, String message) {
        super(message);
        this.failure = Objects.requireNonNull(failure, "failure");
    }

    public ProviderException(ProviderFailure failure, String message, Throwable cause) {
        super(message, cause);
        this.failure = Objects.requireNonNull(failure, "failure");
    }

    public ProviderFailure failure() {
        return failure;
    }
}
