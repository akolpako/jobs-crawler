package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStoreContract;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, ShedLocks.class, MongoSchemaStore.class})
class MongoSchemaStoreTest extends SchemaStoreContract {

    @Autowired
    private MongoSchemaStore store;

    @Override
    protected SchemaStore store() {
        return store;
    }
}
