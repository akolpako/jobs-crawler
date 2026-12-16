package io.github.akolpako.jobscrawler.adapter.out.mongo.secret;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MasterKeyFileTest {

    private static final int SERVERS = 16;

    @TempDir
    private Path home;

    private Path file;
    private MasterKeyFile masterKey;

    @BeforeEach
    void nameFileInMissingFolder() {
        file = home.resolve("secrets/master.key");
        masterKey = new MasterKeyFile(new SecretProperties(file));
    }

    private void fileHolds(String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private String permissionsOf(Path path) throws IOException {
        return PosixFilePermissions.toString(Files.getPosixFilePermissions(path));
    }

    private List<Path> filesOfFolder() throws IOException {
        try (Stream<Path> files = Files.list(file.getParent())) {
            return files.toList();
        }
    }

    private List<SecretKey> keysOfServersStartedTogether() {
        CyclicBarrier start = new CyclicBarrier(SERVERS);
        try (ExecutorService threads = Executors.newFixedThreadPool(SERVERS)) {
            return IntStream.range(0, SERVERS)
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> keyOfNewServer(start), threads))
                    .toList()
                    .stream()
                    .map(CompletableFuture::join)
                    .toList();
        }
    }

    private SecretKey keyOfNewServer(CyclicBarrier start) {
        try {
            start.await();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return new MasterKeyFile(new SecretProperties(file)).readOrCreate();
    }

    @Test
    void readOrCreate_noFile_writesOneLineOf32BytesInBase64() throws IOException {
        SecretKey key = masterKey.readOrCreate();

        assertThat(key.getEncoded()).hasSize(32);
        assertThat(file).hasContent(Base64.getEncoder().encodeToString(key.getEncoded()) + "\n");
        assertThat(filesOfFolder()).containsExactly(file);
    }

    @Test
    void readOrCreate_noFile_onlyTheOwnerReadsFileAndFolder() throws IOException {
        masterKey.readOrCreate();

        assertThat(permissionsOf(file)).isEqualTo("rw-------");
        assertThat(permissionsOf(file.getParent())).isEqualTo("rwx------");
    }

    @Test
    void readOrCreate_secondTime_readsTheSameKey() {
        SecretKey first = masterKey.readOrCreate();

        SecretKey second = masterKey.readOrCreate();

        assertThat(second).isEqualTo(first);
    }

    @Test
    void readOrCreate_severalServersAtOnce_giveAllOneKey() throws IOException {
        List<SecretKey> keys = keysOfServersStartedTogether();

        assertThat(keys).hasSize(SERVERS).containsOnly(masterKey.read());
        assertThat(filesOfFolder()).containsExactly(file);
    }

    @Test
    void read_noFile_refusesAndCreatesNothing() {
        assertThatThrownBy(masterKey::read)
                .isInstanceOf(UnreadableSecretException.class)
                .hasMessage("the file of the master key " + file + " is missing");
        assertThat(file.getParent()).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-a-key!", "c2hvcnQga2V5", "##########"})
    void readOrCreate_damagedFile_refusesWithoutItsContentAndKeepsIt(String content) throws IOException {
        fileHolds(content);

        assertThatThrownBy(masterKey::readOrCreate)
                .isInstanceOf(IllegalStateException.class)
                .hasNoCause()
                .hasMessage("the file of the master key " + file
                        + " is damaged: it must hold 32 bytes in Base64; put back a copy of it or delete it");
        assertThat(file).hasContent(content);
    }

    @Test
    void readOrCreate_folderCannotBeCreated_refusesWithPathAndReason() throws IOException {
        Files.writeString(home.resolve("secrets"), "a file where the folder should be");

        assertThatThrownBy(masterKey::readOrCreate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(file + " cannot be created")
                .hasMessageContaining("FileAlreadyExistsException");
    }
}
