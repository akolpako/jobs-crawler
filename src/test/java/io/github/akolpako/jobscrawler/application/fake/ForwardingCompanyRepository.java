package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public abstract class ForwardingCompanyRepository implements CompanyRepository {

    private final CompanyRepository delegate;

    protected ForwardingCompanyRepository(CompanyRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Company insert(Company company) {
        return delegate.insert(company);
    }

    @Override
    public Company update(Company company) {
        return delegate.update(company);
    }

    @Override
    public Optional<Company> findById(String id) {
        return delegate.findById(id);
    }

    @Override
    public List<Company> findByIds(Collection<String> ids) {
        return delegate.findByIds(ids);
    }

    @Override
    public List<Company> findAll() {
        return delegate.findAll();
    }

    @Override
    public void delete(Company company) {
        delegate.delete(company);
    }
}
