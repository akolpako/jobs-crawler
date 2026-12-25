package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.UnreadableKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.types.Binary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

@MongoSliceTest
class MongoProviderAccessRepositoryTest extends ProviderAccessRepositoryContract {

    private static final String SECRET_PART = "0000000000000000";

    @Autowired
    private MongoProviderAccessRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Autowired
    private MongoTemplate mongo;

    @TempDir
    private Path secrets;

    @Override
    protected ProviderAccessRepository repository() {
        return repository;
    }

    @Test
    void save_key_storesItEncryptedWithHintUnderProvider() {
        repository.save(ModelKeyFixture.create().build());

        documents
                .assertThat("model_keys", "anthropic")
                .hasField("sealedKey.v", 1)
                .hasFields("sealedKey.nonce", "sealedKey.text")
                .holdsNowhere(SECRET_PART)
                .hasField("hint", "AbCd")
                .hasField("savedAt", Date.from(ModelKeyFixture.SAVED_AT))
                .hasNoFields("key", "checkedAt", "checkOutcome");
    }

    @Test
    void save_overStoredKey_encryptsItAgain() {
        ModelKey first = repository.save(ModelKeyFixture.create().build());
        Binary text = storedText();

        repository.save(first);

        documents
                .assertThat("model_keys", "anthropic")
                .holdsNowhere(SECRET_PART)
                .hasField("version", 1L);
        assertThat(storedText()).isNotEqualTo(text);
    }

    private Binary storedText() {
        return Objects.requireNonNull(mongo.findById("anthropic", Document.class, "model_keys"))
                .getEmbedded(List.of("sealedKey", "text"), Binary.class);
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
    class MasterKeyLost {

        private static final ModelKey NEW_KEY =
                ModelKeyFixture.create().withKey("sk-test-1111111111111111WxYz").build();

        private Path file;
        private MongoProviderAccessRepository server;

        @BeforeEach
        void loseMasterKeyOfStoredKey() throws IOException {
            file = secrets.resolve("master.key");
            server = ModelKeyServers.withMasterKey(mongo, file);
            server.save(server.save(ModelKeyFixture.create().build()));
            Files.delete(file);
        }

        @Test
        void find_storedKey_isEmptyWithoutWarning(CapturedOutput output) {
            assertThat(server.find(ProviderKind.ANTHROPIC)).isEmpty();

            assertThat(output.getAll()).doesNotContain("The stored key", SECRET_PART);
            assertThat(file).doesNotExist();
        }

        @Test
        void findUnreadable_storedKey_tellsWhichOneIsLost() {
            assertThat(server.findUnreadable(ProviderKind.ANTHROPIC))
                    .contains(new UnreadableKey(ProviderKind.ANTHROPIC, "AbCd", ModelKeyFixture.SAVED_AT));
        }

        @Test
        void save_newKeyAfterSeveralReads_writesNoWarning(CapturedOutput output) {
            server.find(ProviderKind.ANTHROPIC);
            server.find(ProviderKind.ANTHROPIC);

            server.save(NEW_KEY);

            assertThat(output.getAll()).doesNotContain(" WARN ", "The stored key");
        }

        @Test
        void save_newKey_takesThePlaceOfTheStoredOne() {
            ModelKey saved = server.save(NEW_KEY);

            assertThat(saved).isEqualTo(NEW_KEY.withVersion(2L));
            assertThat(server.find(ProviderKind.ANTHROPIC)).contains(saved);
        }

        @Test
        void save_newKeyWithAnotherMasterKey_takesThePlaceOfTheStoredOne() {
            MongoProviderAccessRepository other = ModelKeyServers.withMasterKey(mongo, secrets.resolve("other.key"));

            ModelKey saved = other.save(NEW_KEY);

            assertThat(other.find(ProviderKind.ANTHROPIC)).contains(saved);
        }

        @Test
        void save_damagedMasterKey_refusesAndKeepsTheStoredKey() throws IOException {
            Files.writeString(file, "damaged");
            Document before = mongo.findById("anthropic", Document.class, "model_keys");

            assertThatThrownBy(() -> server.save(NEW_KEY))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(file.toString());
            assertThat(mongo.findById("anthropic", Document.class, "model_keys"))
                    .isEqualTo(before);
        }

        @Test
        void delete_storedKey_removesIt() {
            server.delete(ProviderKind.ANTHROPIC);

            assertThat(mongo.getCollection("model_keys").countDocuments()).isZero();
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class LogsOnDebug {

        private final List<Logger> loggers = Stream.of(MongoTemplate.class.getName(), "org.mongodb.driver")
                .map(name -> (Logger) LoggerFactory.getLogger(name))
                .toList();
        private List<Level> levels;

        @BeforeEach
        void logTemplateAndDriverOnDebug() {
            levels = loggers.stream().map(Logger::getLevel).collect(Collectors.toCollection(ArrayList::new));
            loggers.forEach(logger -> logger.setLevel(Level.DEBUG));
        }

        @AfterEach
        void restoreLevels() {
            IntStream.range(0, loggers.size()).forEach(i -> loggers.get(i).setLevel(levels.get(i)));
        }

        @Test
        void find_storedKey_logsNoPartOfIt(CapturedOutput output) {
            repository.save(ModelKeyFixture.create().build());

            repository.find(ProviderKind.ANTHROPIC);

            assertThat(output.getAll()).contains("sealedKey").doesNotContain(SECRET_PART);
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
