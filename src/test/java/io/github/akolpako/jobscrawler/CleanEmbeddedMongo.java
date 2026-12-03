package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration.EmbeddedMongoConnectionDetails;
import org.bson.Document;
import org.springframework.context.ApplicationContext;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

/**
 * Deletes every document of the {@link EmbeddedMongo} database before and after each test method, so
 * tests sharing the one server start from an empty database.
 *
 * <p>Cleaning after a test keeps its data out of the startup of the next context: startup runners
 * read the database before any test method of their class runs, and a document left in a shape they
 * refuse would fail that context. Collections and their indexes stay: a cached context created them
 * once on startup. Runs before the test's own {@code @BeforeEach}, so a test can still seed data
 * there. Contexts that are not connected to the embedded server are left alone. Registered in
 * {@code META-INF/spring.factories}.
 */
public class CleanEmbeddedMongo extends AbstractTestExecutionListener {

    @Override
    public void beforeTestMethod(TestContext testContext) {
        deleteAllDocuments(testContext);
    }

    @Override
    public void afterTestMethod(TestContext testContext) {
        deleteAllDocuments(testContext);
    }

    private static void deleteAllDocuments(TestContext testContext) {
        ApplicationContext context = testContext.getApplicationContext();
        if (context.getBeanNamesForType(EmbeddedMongoConnectionDetails.class).length == 0) {
            return;
        }
        MongoOperations mongo = context.getBean(MongoOperations.class);
        for (String collection : mongo.getCollectionNames()) {
            mongo.getCollection(collection).deleteMany(new Document());
        }
    }
}
