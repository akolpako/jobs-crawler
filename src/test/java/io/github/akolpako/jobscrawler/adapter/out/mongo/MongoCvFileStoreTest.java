package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStoreContract;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoCvFileStore.class})
class MongoCvFileStoreTest extends CvFileStoreContract {

    @Autowired
    private MongoCvFileStore files;

    @Override
    protected CvFileStore files() {
        return files;
    }
}
