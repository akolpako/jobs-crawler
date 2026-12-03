package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ProposalsWaiting;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import java.util.List;

/** What waits for the user outside the stages: places to mark or merge, proposals to answer. */
public record Reminders(WaitingPlaces places, RuleProposalRepository proposals) {

    void addTo(List<Attention> attention) {
        places.addTo(attention);
        int waiting = proposals.countPending();
        if (waiting > 0) {
            attention.add(new ProposalsWaiting(waiting));
        }
    }
}
