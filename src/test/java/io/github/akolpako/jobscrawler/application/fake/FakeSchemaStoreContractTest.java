package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStoreContract;

class FakeSchemaStoreContractTest extends SchemaStoreContract {

    private final FakeSchemaStore store = new FakeSchemaStore();

    @Override
    protected SchemaStore store() {
        return store;
    }
}
