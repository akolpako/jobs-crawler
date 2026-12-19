package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceAliasDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicateAliasException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoPlaceRepository implements PlaceRepository {

    private static final Sort BY_KEY = Sort.by("_id");

    private final MongoOperations mongo;

    public MongoPlaceRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Place insert(Place place) {
        if (place.id() != null) {
            throw new IllegalArgumentException("Place " + place.id() + " is already stored");
        }
        if (place.version() != null) {
            throw new IllegalArgumentException("A new place has no version");
        }
        try {
            return mongo.insert(PlaceDocument.from(place, new ObjectId().toHexString()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicatePlaceException(place.name(), e);
        }
    }

    @Override
    public Place update(Place place) {
        String id = place.id();
        if (id == null) {
            throw new IllegalArgumentException("Place is not stored yet");
        }
        Versioned.require(place.version(), "Place " + id);
        try {
            return Versioned.replace(mongo, PlaceDocument.from(place, id), StoreRefusal.PLACE_CHANGED.with(id))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicatePlaceException(place.name(), e);
        }
    }

    @Override
    public void delete(Place place) {
        String id = place.id();
        if (id == null) {
            throw new IllegalArgumentException("Place is not stored yet");
        }
        long version = Versioned.require(place.version(), "Place " + id);
        long removed = mongo.remove(
                        query(where("_id").is(id).and(Versioned.FIELD).is(version)), PlaceDocument.class)
                .getDeletedCount();
        if (removed == 0 && mongo.exists(query(where("_id").is(id)), PlaceDocument.class)) {
            throw new ConcurrentUpdateException(StoreRefusal.PLACE_CHANGED.with(id));
        }
    }

    @Override
    public Optional<Place> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, PlaceDocument.class)).map(PlaceDocument::toDomain);
    }

    @Override
    public Optional<Place> findSame(Place place) {
        String code = place.code();
        Query same = code != null
                ? query(where("code").is(code))
                : query(where("parentId")
                        .is(place.parentId())
                        .and("kind")
                        .is(Keys.of(place.kind()))
                        .and("nameKey")
                        .is(place.nameKey()));
        return Optional.ofNullable(mongo.findOne(same, PlaceDocument.class)).map(PlaceDocument::toDomain);
    }

    @Override
    public List<Place> findAll() {
        return mongo.findAll(PlaceDocument.class).stream()
                .map(PlaceDocument::toDomain)
                .sorted(Comparator.comparing(Place::kind).thenComparing(Place::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    public PlaceAlias insertAlias(PlaceAlias alias) {
        if (alias.version() != null) {
            throw new IllegalArgumentException("A new spelling has no version");
        }
        try {
            return mongo.insert(PlaceAliasDocument.from(alias)).toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicateAliasException(alias.key(), e);
        }
    }

    @Override
    public PlaceAlias updateAlias(PlaceAlias alias) {
        Versioned.require(alias.version(), "Spelling " + alias.key());
        return Versioned.replace(mongo, PlaceAliasDocument.from(alias), StoreRefusal.SPELLING_CHANGED.with(alias.key()))
                .toDomain();
    }

    @Override
    public Optional<PlaceAlias> findAlias(String key) {
        return Optional.ofNullable(mongo.findById(key, PlaceAliasDocument.class))
                .map(PlaceAliasDocument::toDomain);
    }

    @Override
    public List<PlaceAlias> findAliasesByKeys(Collection<String> keys) {
        if (keys.isEmpty()) {
            return List.of();
        }
        return aliases(query(where("_id").in(keys)));
    }

    @Override
    public List<PlaceAlias> findAliasesByKind(Collection<AliasKind> kinds) {
        return aliases(query(where("state").in(kinds.stream().map(Keys::of).toList())));
    }

    @Override
    public List<PlaceAlias> findAliasesOfPlace(String placeId) {
        return aliases(query(where("placeIds").is(placeId)));
    }

    private List<PlaceAlias> aliases(Query query) {
        return mongo.find(query.with(BY_KEY), PlaceAliasDocument.class).stream()
                .map(PlaceAliasDocument::toDomain)
                .toList();
    }
}
