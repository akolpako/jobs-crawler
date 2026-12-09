package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.net.URI;
import org.jspecify.annotations.Nullable;

/** The request does not fit the current state, such as a status change the vacancy's status does not allow; 409. */
public class ConflictException extends LocalizedException {

    /**
     * The problem {@code type} of a name another record already goes by. It tells this 409 from the one of a stale
     * version, after which the client reads again; here it shows the {@code detail}, which names the taken name.
     */
    public static final URI NAME_TAKEN = URI.create("urn:jobs-crawler:problem:name-taken");

    private final @Nullable URI type;

    public ConflictException(Message message) {
        this(message, null);
    }

    /** @param type the problem {@code type}; {@code null} for the default {@code about:blank} */
    public ConflictException(Message message, @Nullable URI type) {
        super(message, null);
        this.type = type;
    }

    /** {@code null} for the default {@code about:blank}. */
    public @Nullable URI type() {
        return type;
    }
}
