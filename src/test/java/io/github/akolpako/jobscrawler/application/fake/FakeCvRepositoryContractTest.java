package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepositoryContract;

class FakeCvRepositoryContractTest extends CvRepositoryContract {

    private final FakeCvRepository repository = new FakeCvRepository();

    @Override
    protected CvRepository repository() {
        return repository;
    }
}
