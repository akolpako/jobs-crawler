package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ApplicationDocument;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class MongoApplicationRepository implements ApplicationRepository {

    private static final Sort NEWEST_FIRST =
            Sort.by(Direction.DESC, "appliedAt").and(Sort.by(Direction.DESC, "_id"));

    private final MongoOperations mongo;

    public MongoApplicationRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Application insert(Application application) {
        if (application.id() != null) {
            throw new IllegalArgumentException("Application " + application.id() + " is already stored");
        }
        if (application.version() != null) {
            throw new IllegalArgumentException("A new application has no version");
        }
        try {
            return mongo.insert(ApplicationDocument.from(application, new ObjectId().toHexString()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw DuplicateApplicationException.of(application, e);
        }
    }

    @Override
    public Application update(Application application) {
        String id = application.id();
        if (id == null) {
            throw new IllegalArgumentException("Application is not stored yet");
        }
        Versioned.require(application.version(), "Application " + id);
        try {
            return Versioned.replace(
                            mongo, ApplicationDocument.from(application, id), StoreRefusal.APPLICATION_CHANGED.with(id))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw DuplicateApplicationException.of(application, e);
        }
    }

    @Override
    public Optional<Application> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, ApplicationDocument.class))
                .map(ApplicationDocument::toDomain);
    }

    @Override
    public Optional<Application> findByVacancyId(String vacancyId) {
        return Optional.ofNullable(mongo.findOne(query(where("vacancyId").is(vacancyId)), ApplicationDocument.class))
                .map(ApplicationDocument::toDomain);
    }

    @Override
    public List<Application> findAll() {
        return find(new Query());
    }

    @Override
    public List<Application> findByCompanyId(String companyId) {
        return find(query(where("companyId").is(companyId)));
    }

    @Override
    public int moveToCompany(String fromCompanyId, String toCompanyId) {
        Update move = new Update().set("companyId", toCompanyId).inc(Versioned.FIELD, 1);
        return (int) mongo.updateMulti(query(where("companyId").is(fromCompanyId)), move, ApplicationDocument.class)
                .getModifiedCount();
    }

    private List<Application> find(Query query) {
        return mongo.find(query.with(NEWEST_FIRST), ApplicationDocument.class).stream()
                .map(ApplicationDocument::toDomain)
                .toList();
    }
}
