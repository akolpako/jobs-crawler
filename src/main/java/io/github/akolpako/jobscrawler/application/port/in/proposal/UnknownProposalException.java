package io.github.akolpako.jobscrawler.application.port.in.proposal;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** A request names a proposal that is not stored. */
public class UnknownProposalException extends LocalizedException {

    public UnknownProposalException(String id) {
        super(RequestRefusal.UNKNOWN_PROPOSAL.with(id), null);
    }
}
