package io.github.akolpako.jobscrawler.application.port.in.proposal;

/** A request names a proposal that is not stored. */
public class UnknownProposalException extends RuntimeException {

    public UnknownProposalException(String id) {
        super("Unknown proposal '" + id + "'");
    }
}
