package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepositoryContract;

class FakeCriteriaRepositoryContractTest extends CriteriaRepositoryContract {

    private final FakeCriteriaRepository repository = new FakeCriteriaRepository();

    @Override
    protected CriteriaRepository repository() {
        return repository;
    }
}
