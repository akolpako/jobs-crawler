package io.github.akolpako.jobscrawler;

import com.mongodb.ConnectionString;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.mongodb.autoconfigure.MongoConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Points the context's Mongo client at the shared {@link EmbeddedMongo} instead of
 * {@code spring.mongodb.uri}, so a test never reaches a real database.
 */
@TestConfiguration(proxyBeanMethods = false)
public class EmbeddedMongoConfiguration {

    /** {@code e2e.database} names another database on the same server; the tests keep the default. */
    @Bean
    EmbeddedMongoConnectionDetails embeddedMongoConnectionDetails(
            @Value("${e2e.database:" + EmbeddedMongo.DATABASE + "}") String database) {
        return new EmbeddedMongoConnectionDetails(database);
    }

    /** Marks a context as connected to the embedded server: {@link CleanEmbeddedMongo} cleans only those. */
    static final class EmbeddedMongoConnectionDetails implements MongoConnectionDetails {

        private final String database;

        EmbeddedMongoConnectionDetails(String database) {
            this.database = database;
        }

        @Override
        public ConnectionString getConnectionString() {
            return EmbeddedMongo.connectionString(database);
        }
    }
}
