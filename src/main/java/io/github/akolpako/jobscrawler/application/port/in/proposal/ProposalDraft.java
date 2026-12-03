package io.github.akolpako.jobscrawler.application.port.in.proposal;

import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import java.util.Objects;

/**
 * A proposal the agent makes.
 *
 * @param evidence      the grounds for the user, with the figures
 * @param evidenceCount the figure the grounds rest on: rejections, marks or titles
 */
public record ProposalDraft(ProposalSource source, String evidence, int evidenceCount, RuleChange change) {

    public ProposalDraft {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(evidence, "evidence");
        Objects.requireNonNull(change, "change");
    }
}
