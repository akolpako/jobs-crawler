package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of a proposal of a rule change. */
public enum ProposalRefusal implements MessageKey {
    EVIDENCE_COUNT,
    WAITING,
    REJECTED_EARLIER,
    DECIDED,
    SCORED_KEY,
    ADD_FIELDS,
    REMOVE_AFTER,
    ADD_KEY,
    UPDATE_SAME,
    OP_NEEDS,
    WRONG_FORMAT,
    KEY_CHANGES,
    REASON_NEEDED,
    LIMIT,
    OUTDATED_CHANGE;

    @Override
    public String key() {
        return "proposal." + name().toLowerCase(Locale.ROOT);
    }
}
