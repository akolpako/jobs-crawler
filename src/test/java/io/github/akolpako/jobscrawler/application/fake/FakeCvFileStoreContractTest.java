package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStoreContract;

class FakeCvFileStoreContractTest extends CvFileStoreContract {

    private final FakeCvFileStore files = new FakeCvFileStore();

    @Override
    protected CvFileStore files() {
        return files;
    }
}
