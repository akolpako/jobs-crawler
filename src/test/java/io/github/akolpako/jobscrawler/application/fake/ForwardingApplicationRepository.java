package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.util.List;
import java.util.Optional;

public abstract class ForwardingApplicationRepository implements ApplicationRepository {

    private final ApplicationRepository delegate;

    protected ForwardingApplicationRepository(ApplicationRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Application insert(Application application) {
        return delegate.insert(application);
    }

    @Override
    public Application update(Application application) {
        return delegate.update(application);
    }

    @Override
    public Optional<Application> findById(String id) {
        return delegate.findById(id);
    }

    @Override
    public Optional<Application> findByVacancyId(String vacancyId) {
        return delegate.findByVacancyId(vacancyId);
    }

    @Override
    public List<Application> findAll() {
        return delegate.findAll();
    }

    @Override
    public List<Application> findByCompanyId(String companyId) {
        return delegate.findByCompanyId(companyId);
    }

    @Override
    public int moveToCompany(String fromCompanyId, String toCompanyId) {
        return delegate.moveToCompany(fromCompanyId, toCompanyId);
    }
}
