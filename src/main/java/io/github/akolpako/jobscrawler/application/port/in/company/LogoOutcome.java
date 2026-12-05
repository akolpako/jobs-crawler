package io.github.akolpako.jobscrawler.application.port.in.company;

/** What came of a logo the agent gave. */
public sealed interface LogoOutcome {

    /** @param from the link the stored picture came from */
    record Stored(String from) implements LogoOutcome {}

    /** @param from the link the stored logo came from and the agent gave again; nothing was downloaded */
    record AlreadyFrom(String from) implements LogoOutcome {}

    /** @param reason why every link tried gave no logo, link by link */
    record Refused(String reason) implements LogoOutcome {}

    /** @param reason why no link gave a picture to replace the stored logo with, which stays */
    record NotReplaced(String reason) implements LogoOutcome {}
}
