package io.github.akolpako.jobscrawler.application.port.out.proposal;

/** Another proposal of the same change waits already: another call or instance stored it first. */
public class DuplicateProposalException extends RuntimeException {

    public DuplicateProposalException(String fingerprint, Throwable cause) {
        super("A proposal of the change " + fingerprint + " waits already", cause);
    }

    public DuplicateProposalException(String fingerprint) {
        super("A proposal of the change " + fingerprint + " waits already");
    }
}
