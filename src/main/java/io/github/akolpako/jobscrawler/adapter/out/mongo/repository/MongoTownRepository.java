package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.TownDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoTownRepository implements TownRepository {

    private static final Pattern NOT_IN_A_KEY = Pattern.compile("[^\\p{L}\\p{M} ]");
    private static final Sort LARGER_FIRST = Sort.by(Sort.Order.desc("population"), Sort.Order.asc("_id"));

    private final MongoOperations mongo;

    MongoTownRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<TownFile> findFile(String country) {
        return Optional.ofNullable(mongo.findById(country, TownFileDocument.class))
                .map(TownFileDocument::toDomain);
    }

    @Override
    public List<TownFile> findFiles() {
        return mongo.findAll(TownFileDocument.class).stream()
                .map(TownFileDocument::toDomain)
                .toList();
    }

    @Override
    public TownFile insertFile(TownFile file) {
        if (file.version() != null) {
            throw new IllegalArgumentException("A new town file has no version");
        }
        try {
            return mongo.insert(TownFileDocument.from(file)).toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(StoreRefusal.TOWNS_STORED.with(file.country()), e);
        }
    }

    @Override
    public TownFile updateFile(TownFile file) {
        Versioned.require(file.version(), "Town file " + file.country());
        return Versioned.replace(mongo, TownFileDocument.from(file), StoreRefusal.TOWNS_CHANGED.with(file.country()))
                .toDomain();
    }

    @Override
    public void deleteFile(String country) {
        deleteTowns(country);
        mongo.remove(query(where("_id").is(country)), TownFileDocument.class);
    }

    @Override
    public void deleteTowns(String country) {
        mongo.remove(query(where("country").is(country)), TownDocument.class);
    }

    @Override
    public void insertTowns(List<Town> towns) {
        if (towns.isEmpty()) {
            return;
        }
        mongo.insert(towns.stream().map(TownDocument::from).toList(), TownDocument.class);
    }

    @Override
    public List<Town> findTownsStartingWith(Collection<String> countries, String prefix, int limit) {
        return mongo.find(startingWith(countries, prefix).with(LARGER_FIRST).limit(limit), TownDocument.class).stream()
                .map(TownDocument::toDomain)
                .toList();
    }

    @Override
    public long countTownsStartingWith(Collection<String> countries, String prefix) {
        return mongo.count(startingWith(countries, prefix), TownDocument.class);
    }

    @Override
    public List<Town> findTownsNamed(String country, String key) {
        return mongo
                .find(query(where("country").is(country).and("keys").is(key)).with(LARGER_FIRST), TownDocument.class)
                .stream()
                .map(TownDocument::toDomain)
                .toList();
    }

    /**
     * An anchored pattern, so that the index on the keys finds the range of keys with this beginning. A key has only
     * letters, their marks and spaces, nothing a pattern reads as a sign.
     */
    private static Query startingWith(Collection<String> countries, String prefix) {
        return query(Criteria.where("country")
                .in(countries)
                .and("keys")
                .regex("^" + NOT_IN_A_KEY.matcher(prefix).replaceAll("")));
    }
}
