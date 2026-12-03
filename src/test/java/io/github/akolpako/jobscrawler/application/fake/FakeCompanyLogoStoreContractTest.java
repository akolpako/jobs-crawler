package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStoreContract;

class FakeCompanyLogoStoreContractTest extends CompanyLogoStoreContract {

    private final FakeCompanyLogoStore store = new FakeCompanyLogoStore();

    @Override
    protected CompanyLogoStore store() {
        return store;
    }
}
