package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CvDocument;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoCvRepository implements CvRepository {

    private final MongoOperations mongo;

    MongoCvRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<Cv> find() {
        return Optional.ofNullable(mongo.findById(CvDocument.ID, CvDocument.class))
                .map(CvDocument::toDomain);
    }

    @Override
    public Cv save(Cv cv) {
        try {
            return Versioned.replace(mongo, CvDocument.from(cv), CvRefusal.CHANGED.with())
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(CvRefusal.CHANGED.with(), e);
        }
    }

    @Override
    public Cv delete(long version) {
        Query stored = Query.query(
                Criteria.where("_id").is(CvDocument.ID).and(Versioned.FIELD).is(version));
        CvDocument deleted = mongo.findAndRemove(stored, CvDocument.class);
        if (deleted == null) {
            throw new ConcurrentUpdateException(CvRefusal.CHANGED.with());
        }
        return deleted.toDomain();
    }
}
