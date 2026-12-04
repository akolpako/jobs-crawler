package io.github.akolpako.jobscrawler.application.port.out.proposal;

import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** Another proposal of the same change waits already: another call or instance stored it first. */
public class DuplicateProposalException extends LocalizedException {

    public DuplicateProposalException(String fingerprint, Throwable cause) {
        super(StoreRefusal.DUPLICATE_PROPOSAL.with(fingerprint), cause);
    }

    public DuplicateProposalException(String fingerprint) {
        super(StoreRefusal.DUPLICATE_PROPOSAL.with(fingerprint), null);
    }
}
