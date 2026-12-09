package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CriteriaDocument;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.DuplicateCriteriaVersionException;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoCriteriaRepository implements CriteriaRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Direction.DESC, "_id");

    private final MongoOperations mongo;

    public MongoCriteriaRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void insert(CriteriaVersion version) {
        try {
            mongo.insert(CriteriaDocument.from(version));
        } catch (DuplicateKeyException e) {
            throw new DuplicateCriteriaVersionException(version.version(), e);
        }
    }

    @Override
    public Optional<CriteriaVersion> findActive() {
        return Optional.ofNullable(mongo.findOne(new Query().with(NEWEST_FIRST).limit(1), CriteriaDocument.class))
                .map(CriteriaDocument::toDomain);
    }

    @Override
    public Optional<CriteriaVersion> findByVersion(int version) {
        return Optional.ofNullable(mongo.findById(version, CriteriaDocument.class))
                .map(CriteriaDocument::toDomain);
    }

    @Override
    public List<CriteriaVersion> findAll() {
        return mongo.find(new Query().with(NEWEST_FIRST), CriteriaDocument.class).stream()
                .map(CriteriaDocument::toDomain)
                .toList();
    }
}
