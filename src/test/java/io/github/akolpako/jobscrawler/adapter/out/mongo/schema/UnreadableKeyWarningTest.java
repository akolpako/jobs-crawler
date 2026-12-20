package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.ModelKeyServers;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
@ExtendWith(OutputCaptureExtension.class)
class UnreadableKeyWarningTest {

    private static final String SECRET_PART = "0000000000000000";
    private static final String OTHER_MASTER_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Autowired
    private MongoOperations mongo;

    @TempDir
    private Path secrets;

    private Path file;

    @BeforeEach
    void nameMasterKeyFile() {
        file = secrets.resolve("master.key");
    }

    private void storeKey() {
        ModelKeyServers.withMasterKey(mongo, file).save(ModelKeyFixture.create().build());
    }

    private void startServer() {
        new UnreadableKeyWarning(ModelKeyServers.withMasterKey(mongo, file)).run(new DefaultApplicationArguments());
    }

    private Document storedKey() {
        return mongo.findById("anthropic", Document.class, "model_keys");
    }

    private static List<String> warnings(CapturedOutput output) {
        return output.getAll().lines().filter(line -> line.contains(" WARN ")).toList();
    }

    @Test
    void run_fileMissing_warnsOnceAndCreatesNoFile(CapturedOutput output) throws IOException {
        storeKey();
        Files.delete(file);
        Document before = storedKey();

        startServer();

        assertThat(warnings(output))
                .singleElement(STRING)
                .contains("The stored key of Anthropic", "is missing", file.toString())
                .contains("Enter the key again in Settings → AI");
        assertThat(output.getAll()).doesNotContain(SECRET_PART);
        assertThat(file).doesNotExist();
        assertThat(storedKey()).isEqualTo(before);
    }

    @Test
    void run_anotherMasterKey_warnsOnceWithoutEitherKey(CapturedOutput output) throws IOException {
        storeKey();
        Files.writeString(file, OTHER_MASTER_KEY);

        startServer();

        assertThat(warnings(output)).singleElement(STRING).contains("another master key", file.toString());
        assertThat(output.getAll()).doesNotContain(SECRET_PART, OTHER_MASTER_KEY);
        assertThat(file).hasContent(OTHER_MASTER_KEY);
    }

    @Test
    void run_damagedFile_warnsOnceWithoutItsContent(CapturedOutput output) throws IOException {
        storeKey();
        Files.writeString(file, "damaged-content");

        startServer();

        assertThat(warnings(output)).singleElement(STRING).contains("is damaged", file.toString());
        assertThat(output.getAll()).doesNotContain(SECRET_PART, "damaged-content");
        assertThat(file).hasContent("damaged-content");
    }

    @Test
    void run_fileThatCannotBeRead_warnsOnce(CapturedOutput output) throws IOException {
        storeKey();
        Files.delete(file);
        Files.createDirectory(file);

        startServer();

        assertThat(warnings(output)).singleElement(STRING).contains("cannot be read", file.toString());
    }

    @Test
    void run_readableKey_writesNoWarning(CapturedOutput output) {
        storeKey();

        startServer();

        assertThat(warnings(output)).isEmpty();
    }

    @Test
    void run_noStoredKey_writesNoWarningAndCreatesNoFile(CapturedOutput output) {
        startServer();

        assertThat(warnings(output)).isEmpty();
        assertThat(file).doesNotExist();
    }
}
