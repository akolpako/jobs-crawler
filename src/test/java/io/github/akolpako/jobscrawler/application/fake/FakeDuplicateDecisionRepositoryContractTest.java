package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepositoryContract;

class FakeDuplicateDecisionRepositoryContractTest extends DuplicateDecisionRepositoryContract {

    private final FakeDuplicateDecisionRepository repository = new FakeDuplicateDecisionRepository();

    @Override
    protected DuplicateDecisionRepository repository() {
        return repository;
    }
}
