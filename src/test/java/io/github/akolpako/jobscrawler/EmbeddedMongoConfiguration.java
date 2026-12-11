package io.github.akolpako.jobscrawler;

import com.mongodb.ConnectionString;
import org.springframework.boot.mongodb.autoconfigure.MongoConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Points the context's Mongo client at the shared {@link EmbeddedMongo} instead of
 * {@code spring.mongodb.uri}, so a test never reaches a real database.
 */
@TestConfiguration(proxyBeanMethods = false)
public class EmbeddedMongoConfiguration {

    @Bean
    EmbeddedMongoConnectionDetails embeddedMongoConnectionDetails() {
        return new EmbeddedMongoConnectionDetails();
    }

    /** Marks a context as connected to the embedded server: {@link CleanEmbeddedMongo} cleans only those. */
    static final class EmbeddedMongoConnectionDetails implements MongoConnectionDetails {

        @Override
        public ConnectionString getConnectionString() {
            return EmbeddedMongo.connectionString();
        }
    }
}
