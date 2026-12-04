package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Thread-safe, so tests can run use cases in parallel over it. */
public final class FakeCompanyRepository implements CompanyRepository {

    private final Map<String, Company> companies = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public synchronized Company insert(Company company) {
        if (company.id() != null) {
            throw new IllegalArgumentException("Company " + company.id() + " is already stored");
        }
        if (company.version() != null) {
            throw new IllegalArgumentException("A new company has no version");
        }
        requireKeyFree(company, null);
        Company stored = company.stored("c" + nextId++, 0L);
        companies.put(stored.id(), stored);
        return stored;
    }

    @Override
    public synchronized Company update(Company company) {
        String id = company.id();
        if (id == null) {
            throw new IllegalArgumentException("Company is not stored yet");
        }
        Long version = company.version();
        if (version == null) {
            throw new IllegalArgumentException("Company " + id + " has no version");
        }
        Company current = companies.get(id);
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.COMPANY_CHANGED.with(id));
        }
        requireKeyFree(company, id);
        Company stored = company.stored(id, version + 1);
        companies.put(id, stored);
        return stored;
    }

    @Override
    public synchronized void delete(Company company) {
        String id = company.id();
        Long version = company.version();
        if (id == null || version == null) {
            throw new IllegalArgumentException("Company is not stored yet");
        }
        Company current = companies.get(id);
        if (current == null) {
            return;
        }
        if (!version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.COMPANY_CHANGED.with(id));
        }
        companies.remove(id);
    }

    @Override
    public synchronized Optional<Company> findById(String id) {
        return Optional.ofNullable(companies.get(id));
    }

    @Override
    public synchronized List<Company> findByIds(Collection<String> ids) {
        return ids.stream()
                .distinct()
                .map(companies::get)
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public synchronized List<Company> findAll() {
        return companies.values().stream()
                .sorted(Comparator.comparing(Company::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private void requireKeyFree(Company company, String ownId) {
        boolean taken = companies.values().stream()
                .anyMatch(other -> !other.id().equals(ownId) && other.nameKey().equals(company.nameKey()));
        if (taken) {
            throw new DuplicateCompanyException(company.name());
        }
    }
}
