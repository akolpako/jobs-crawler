package io.github.akolpako.jobscrawler.application.port.in.company;

/** What came of a logo the agent gave. */
public sealed interface LogoOutcome {

    /** @param from the link the stored picture came from */
    record Stored(String from) implements LogoOutcome {}

    /** The company has a logo already; nothing was downloaded. */
    record Kept() implements LogoOutcome {}

    /** @param reason why every link tried gave no logo, link by link */
    record Refused(String reason) implements LogoOutcome {}
}
