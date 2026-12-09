package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStoreContract;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoCvFileStoreTest extends CvFileStoreContract {

    @Autowired
    private MongoCvFileStore files;

    @Override
    protected CvFileStore files() {
        return files;
    }
}
