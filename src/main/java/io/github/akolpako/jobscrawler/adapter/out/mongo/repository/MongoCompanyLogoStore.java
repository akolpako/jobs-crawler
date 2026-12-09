package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.ReplaceOptions;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import java.util.Objects;
import java.util.Optional;
import org.bson.Document;
import org.bson.types.Binary;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

/**
 * {@code company_logos}: {@code {_id: <company id>, png: <binary>}}. A document is replaced whole and is the same
 * whoever writes it, so it carries no version: two instances storing the logo of one company store the same picture.
 */
@Repository
public class MongoCompanyLogoStore implements CompanyLogoStore {

    public static final String COLLECTION = "company_logos";
    private static final String PNG = "png";

    private final MongoOperations mongo;

    public MongoCompanyLogoStore(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void save(String companyId, LogoPng logo) {
        collection()
                .replaceOne(
                        byId(companyId),
                        byId(companyId).append(PNG, new Binary(logo.bytes())),
                        new ReplaceOptions().upsert(true));
    }

    @Override
    public Optional<LogoPng> find(String companyId) {
        return Optional.ofNullable(collection().find(byId(companyId)).first())
                .map(document ->
                        new LogoPng(Objects.requireNonNull(document.get(PNG, Binary.class), "company_logos.png")
                                .getData()));
    }

    @Override
    public void delete(String companyId) {
        collection().deleteOne(byId(companyId));
    }

    /**
     * The driver's own collection: the template would turn an id written like an object id into one, and the id of a
     * company is stored here as the text it is.
     */
    private MongoCollection<Document> collection() {
        return mongo.getCollection(COLLECTION);
    }

    private static Document byId(String companyId) {
        return new Document("_id", companyId);
    }
}
