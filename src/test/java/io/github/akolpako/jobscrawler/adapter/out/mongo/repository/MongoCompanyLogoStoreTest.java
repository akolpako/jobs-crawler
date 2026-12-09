package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStoreContract;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoCompanyLogoStoreTest extends CompanyLogoStoreContract {

    @Autowired
    private MongoCompanyLogoStore store;

    @Override
    protected CompanyLogoStore store() {
        return store;
    }
}
