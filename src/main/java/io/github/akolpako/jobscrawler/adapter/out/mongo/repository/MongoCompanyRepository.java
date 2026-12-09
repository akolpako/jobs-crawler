package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoCompanyRepository implements CompanyRepository {

    private final MongoOperations mongo;

    public MongoCompanyRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Company insert(Company company) {
        if (company.id() != null) {
            throw new IllegalArgumentException("Company " + company.id() + " is already stored");
        }
        if (company.version() != null) {
            throw new IllegalArgumentException("A new company has no version");
        }
        try {
            return mongo.insert(CompanyDocument.from(company, new ObjectId().toHexString()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicateCompanyException(company.name(), e);
        }
    }

    @Override
    public Company update(Company company) {
        String id = company.id();
        if (id == null) {
            throw new IllegalArgumentException("Company is not stored yet");
        }
        Versioned.require(company.version(), "Company " + id);
        try {
            return Versioned.replace(mongo, CompanyDocument.from(company, id), StoreRefusal.COMPANY_CHANGED.with(id))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicateCompanyException(company.name(), e);
        }
    }

    @Override
    public void delete(Company company) {
        String id = company.id();
        if (id == null) {
            throw new IllegalArgumentException("Company is not stored yet");
        }
        long version = Versioned.require(company.version(), "Company " + id);
        long removed = mongo.remove(
                        new Query(Criteria.where("_id")
                                .is(id)
                                .and(Versioned.FIELD)
                                .is(version)),
                        CompanyDocument.class)
                .getDeletedCount();
        if (removed == 0 && mongo.exists(new Query(Criteria.where("_id").is(id)), CompanyDocument.class)) {
            throw new ConcurrentUpdateException(StoreRefusal.COMPANY_CHANGED.with(id));
        }
    }

    @Override
    public Optional<Company> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, CompanyDocument.class)).map(CompanyDocument::toDomain);
    }

    @Override
    public List<Company> findByIds(Collection<String> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return mongo.find(query(where("_id").in(ids)), CompanyDocument.class).stream()
                .map(CompanyDocument::toDomain)
                .toList();
    }

    @Override
    public List<Company> findAll() {
        return mongo.findAll(CompanyDocument.class).stream()
                .map(CompanyDocument::toDomain)
                .sorted(Comparator.comparing(Company::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
