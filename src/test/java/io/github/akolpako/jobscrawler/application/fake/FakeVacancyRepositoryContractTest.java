package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepositoryContract;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;

class FakeVacancyRepositoryContractTest extends VacancyRepositoryContract {

    private final FakeVacancyRepository repository = new FakeVacancyRepository();

    @Override
    protected VacancyRepository repository() {
        return repository;
    }

    @Override
    protected VacancyTraces traces() {
        return repository;
    }
}
