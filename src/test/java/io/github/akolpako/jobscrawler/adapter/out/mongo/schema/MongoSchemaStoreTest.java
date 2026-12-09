package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStoreContract;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoSchemaStoreTest extends SchemaStoreContract {

    @Autowired
    private MongoSchemaStore store;

    @Override
    protected SchemaStore store() {
        return store;
    }
}
