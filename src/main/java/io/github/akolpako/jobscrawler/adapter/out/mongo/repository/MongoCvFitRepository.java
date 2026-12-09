package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CvFitDocument;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoCvFitRepository implements CvFitRepository {

    private final MongoOperations mongo;

    MongoCvFitRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<CvFitAdvice> find(String vacancyId) {
        return Optional.ofNullable(mongo.findById(vacancyId, CvFitDocument.class))
                .map(CvFitDocument::toDomain);
    }

    @Override
    public CvFitAdvice save(CvFitAdvice advice) {
        try {
            return Versioned.replace(mongo, CvFitDocument.from(advice), CvRefusal.CHANGED.with())
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(CvRefusal.CHANGED.with(), e);
        }
    }

    @Override
    public void deleteOfCv(String cvId) {
        mongo.remove(Query.query(Criteria.where("cvId").is(cvId)), CvFitDocument.class);
    }

    @Override
    public void deleteAll() {
        mongo.remove(new Query(), CvFitDocument.class);
    }

    @Override
    public long deleteOrphans(@Nullable String keep, Instant before) {
        Criteria old = Criteria.where("at").lt(before);
        Criteria orphans = keep == null ? old : old.and("cvId").ne(keep);
        return mongo.remove(Query.query(orphans), CvFitDocument.class).getDeletedCount();
    }
}
