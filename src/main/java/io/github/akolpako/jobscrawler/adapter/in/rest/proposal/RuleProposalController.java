package io.github.akolpako.jobscrawler.adapter.in.rest.proposal;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.UnknownProposalException;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The agent's proposals to change the rules and the user's answers given in the UI. */
@RestController
@RequestMapping("/api/rule-proposals")
class RuleProposalController {

    /** The agent makes at most five a run; the page shows them all at once. */
    private static final int LIMIT = 200;

    private final ManageRuleProposalsUseCase proposals;

    RuleProposalController(ManageRuleProposalsUseCase proposals) {
        this.proposals = proposals;
    }

    /** Newest first; {@code status} (repeated) keeps those statuses, without it all. */
    @GetMapping
    List<RuleProposalResponse> list(
            @KeysOf(ProposalStatus.class) @RequestParam(name = "status", required = false) @Nullable
                    List<String> statuses) {
        List<ProposalStatus> wanted = statuses == null
                ? List.of()
                : statuses.stream()
                        .map(key -> ApiKeys.parse(ProposalStatus.class, key, "status"))
                        .toList();
        return proposals.list(wanted, LIMIT).stream()
                .map(RuleProposalResponse::from)
                .toList();
    }

    /**
     * Accepting applies the change, or makes the proposal outdated when its rule changed otherwise since; 409 when
     * it was answered already, 400 for a rejection without a reason.
     */
    @PostMapping("/{id}/decision")
    RuleProposalResponse decide(@PathVariable String id, @RequestBody DecisionRequest request) {
        try {
            return RuleProposalResponse.from(proposals.decide(id, request.toAnswer(DecisionChannel.UI)));
        } catch (UnknownProposalException e) {
            throw new NotFoundException(RestRefusal.NO_PROPOSAL.with(id));
        }
    }
}
