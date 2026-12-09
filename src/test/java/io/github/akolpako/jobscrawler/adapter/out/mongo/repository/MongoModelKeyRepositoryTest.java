package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

@MongoSliceTest
class MongoModelKeyRepositoryTest extends ModelKeyRepositoryContract {

    private static final String SECRET_PART = "0000000000000000";

    @Autowired
    private MongoModelKeyRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected ModelKeyRepository repository() {
        return repository;
    }

    @Test
    void save_key_storesItWithHintUnderProvider() {
        repository.save(ModelKeyFixture.create().build());

        documents
                .assertThat("model_keys", "anthropic")
                .hasField("key", ModelKeyFixture.KEY)
                .hasField("hint", "AbCd")
                .hasField("savedAt", Date.from(ModelKeyFixture.SAVED_AT))
                .hasNoFields("checkedAt", "checkOutcome");
    }

    @Test
    void find_whileStoredKeyIsRewritten_alwaysFindsIt() {
        repository.save(ModelKeyFixture.create().build());

        assertThat(missesWhileRewritten(200)).isZero();
    }

    private int missesWhileRewritten(int rewrites) {
        AtomicInteger misses = new AtomicInteger();
        CompletableFuture<Void> writer = CompletableFuture.runAsync(() -> rewrite(rewrites));
        CompletableFuture<?>[] readers = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.runAsync(() -> countMisses(writer, misses)))
                .toArray(CompletableFuture[]::new);
        CompletableFuture.allOf(readers).join();
        writer.join();
        return misses.get();
    }

    private void rewrite(int times) {
        IntStream.range(0, times)
                .forEach(i ->
                        repository.save(repository.find(ProviderKind.ANTHROPIC).orElseThrow()));
    }

    private void countMisses(CompletableFuture<Void> writer, AtomicInteger misses) {
        while (!writer.isDone()) {
            if (repository.find(ProviderKind.ANTHROPIC).isEmpty()) {
                misses.incrementAndGet();
            }
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class TemplateLogsOnDebug {

        private final Logger template = (Logger) LoggerFactory.getLogger(MongoTemplate.class);
        private Level level;

        @BeforeEach
        void logTemplateOnDebug() {
            level = template.getLevel();
            template.setLevel(Level.DEBUG);
        }

        @AfterEach
        void restoreLevel() {
            template.setLevel(level);
        }

        @Test
        void save_newKey_logsNoPartOfIt(CapturedOutput output) {
            repository.save(ModelKeyFixture.create().build());

            assertThat(output.getAll()).contains("model_keys").doesNotContain(SECRET_PART);
        }

        @Test
        void save_overStoredKey_logsNoPartOfIt(CapturedOutput output) {
            ModelKey stored = repository.save(ModelKeyFixture.create()
                    .withSavedAt(Instant.parse("2026-12-01T09:00:00Z"))
                    .build());

            repository.save(
                    ModelKeyFixture.create().withVersion(stored.version()).build());

            assertThat(output.getAll()).contains("model_keys").doesNotContain(SECRET_PART);
        }
    }
}
