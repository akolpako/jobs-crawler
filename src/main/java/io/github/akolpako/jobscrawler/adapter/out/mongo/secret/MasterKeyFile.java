package io.github.akolpako.jobscrawler.adapter.out.mongo.secret;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * The file of the master key: 32 random bytes as one line of Base64. The file is read on every use, so that a server
 * sees at once when it was replaced or lost. An existing file is never changed, whatever it holds: another server may
 * need it.
 */
@Component
@EnableConfigurationProperties(SecretProperties.class)
public class MasterKeyFile {

    private static final Logger log = LoggerFactory.getLogger(MasterKeyFile.class);
    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path file;

    public MasterKeyFile(SecretProperties properties) {
        this.file = properties.file();
    }

    Path path() {
        return file;
    }

    /**
     * The master key, without ever creating the file.
     *
     * @throws UnreadableSecretException when the file is missing, cannot be read or holds no key
     */
    SecretKey read() {
        byte[] content;
        try {
            content = Files.readAllBytes(file);
        } catch (NoSuchFileException e) {
            throw new UnreadableSecretException("the file of the master key " + file + " is missing", e);
        } catch (IOException e) {
            throw new UnreadableSecretException(
                    "the file of the master key " + file + " cannot be read (" + e + "); let the server read it", e);
        }
        return keyIn(content);
    }

    /**
     * The master key, from a new file when there is none.
     *
     * @throws UnreadableSecretException when the file cannot be created or read, or holds no key
     */
    SecretKey readOrCreate() {
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
            create();
        }
        return read();
    }

    private SecretKey keyIn(byte[] content) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(new String(content, StandardCharsets.ISO_8859_1).strip());
        } catch (IllegalArgumentException e) {
            // Its message quotes a character of the file, so it is not passed on as the cause.
            throw damaged();
        }
        if (key.length != KEY_BYTES) {
            throw damaged();
        }
        return new SecretKeySpec(key, "AES");
    }

    private UnreadableSecretException damaged() {
        return new UnreadableSecretException("the file of the master key " + file
                + " is damaged: it must hold 32 bytes in Base64; put back a copy of it or delete it");
    }

    private void create() {
        try {
            Path directory = file.resolveSibling("");
            Files.createDirectories(directory, only("rwx------"));
            Path complete = Files.createTempFile(directory, "master", ".tmp", only("rw-------"));
            try {
                writeNewKey(complete);
                publish(complete);
            } finally {
                discard(complete);
            }
        } catch (IOException e) {
            throw new UnreadableSecretException(
                    "the file of the master key " + file + " cannot be created (" + e + ")", e);
        }
    }

    private static void writeNewKey(Path target) throws IOException {
        byte[] key = new byte[KEY_BYTES];
        RANDOM.nextBytes(key);
        ByteBuffer line =
                ByteBuffer.wrap((Base64.getEncoder().encodeToString(key) + "\n").getBytes(StandardCharsets.US_ASCII));
        try (FileChannel channel = FileChannel.open(target, StandardOpenOption.WRITE)) {
            while (line.hasRemaining()) {
                channel.write(line);
            }
            // Documents encrypted with the key are on the disk of the database soon; the key must not come later.
            channel.force(true);
        }
    }

    /** A link shows the file whole and, unlike a move, never replaces the one another server was first to create. */
    private void publish(Path complete) throws IOException {
        try {
            Files.createLink(file, complete);
            log.info("Created the file of the master key {}", file);
        } catch (FileAlreadyExistsException e) {
            log.info("Another server was first to create the file of the master key {}", file);
        } catch (UnsupportedOperationException e) {
            throw new IOException("the file system has no hard links", e);
        }
    }

    private static void discard(Path complete) {
        try {
            Files.deleteIfExists(complete);
        } catch (IOException e) {
            log.warn("Delete {} by hand, it holds the master key: {}", complete, e.toString());
        }
    }

    private FileAttribute<?>[] only(String permissions) {
        if (!file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            return new FileAttribute<?>[0];
        }
        return new FileAttribute<?>[] {
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(permissions))
        };
    }
}
