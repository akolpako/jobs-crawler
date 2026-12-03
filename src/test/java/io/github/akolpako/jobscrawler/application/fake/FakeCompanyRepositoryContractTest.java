package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepositoryContract;

class FakeCompanyRepositoryContractTest extends CompanyRepositoryContract {

    private final FakeCompanyRepository repository = new FakeCompanyRepository();

    @Override
    protected CompanyRepository repository() {
        return repository;
    }
}
