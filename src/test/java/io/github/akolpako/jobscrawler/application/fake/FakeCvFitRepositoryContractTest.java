package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepositoryContract;

class FakeCvFitRepositoryContractTest extends CvFitRepositoryContract {

    private final FakeCvFitRepository repository = new FakeCvFitRepository();

    @Override
    protected CvFitRepository repository() {
        return repository;
    }
}
