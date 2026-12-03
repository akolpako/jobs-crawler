package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepositoryContract;

class FakeRuleProposalRepositoryContractTest extends RuleProposalRepositoryContract {

    private final FakeRuleProposalRepository repository = new FakeRuleProposalRepository();

    @Override
    protected RuleProposalRepository repository() {
        return repository;
    }
}
