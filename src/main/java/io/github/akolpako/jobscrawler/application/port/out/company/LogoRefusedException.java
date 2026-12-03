package io.github.akolpako.jobscrawler.application.port.out.company;

import org.jspecify.annotations.Nullable;

/**
 * A link gives no logo the server takes: unreachable, not an image, an SVG, too small or too large. The message is
 * the reason, as the agent reads it.
 */
public class LogoRefusedException extends RuntimeException {

    private final boolean temporary;

    /** A final refusal: the link answered, and not with a picture the server takes. */
    public LogoRefusedException(String reason) {
        this(reason, false, null);
    }

    public LogoRefusedException(String reason, Throwable cause) {
        this(reason, false, cause);
    }

    /**
     * @param temporary the link did not answer in time or its server failed: another attempt later may give the logo
     */
    public LogoRefusedException(String reason, boolean temporary, @Nullable Throwable cause) {
        super(reason, cause);
        this.temporary = temporary;
    }

    public boolean temporary() {
        return temporary;
    }
}
