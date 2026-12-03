package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStoreContract;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoCompanyLogoStore.class})
class MongoCompanyLogoStoreTest extends CompanyLogoStoreContract {

    @Autowired
    private MongoCompanyLogoStore store;

    @Override
    protected CompanyLogoStore store() {
        return store;
    }
}
