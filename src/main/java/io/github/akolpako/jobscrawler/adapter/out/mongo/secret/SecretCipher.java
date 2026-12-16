package io.github.akolpako.jobscrawler.adapter.out.mongo.secret;

import io.github.akolpako.jobscrawler.adapter.out.mongo.SealedKeyDocument;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.bson.types.Binary;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Encrypts a secret of a stored document with AES-256-GCM under the master key. The collection, the id and the format
 * are authenticated with it, so an encrypted secret moved to another document does not open there.
 */
@Component
public class SecretCipher {

    private static final int FORMAT = 1;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MasterKeyFile masterKey;

    public SecretCipher(MasterKeyFile masterKey) {
        this.masterKey = masterKey;
    }

    /**
     * Encrypts under a new nonce; creates the master key when there is none yet.
     *
     * @throws UnreadableSecretException when the master key can be neither read nor created
     */
    public SealedKeyDocument seal(String collection, String id, String secret) {
        SecretKey key = masterKey.readOrCreate();
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        try {
            byte[] text = cipher(Cipher.ENCRYPT_MODE, key, nonce, collection, id)
                    .doFinal(secret.getBytes(StandardCharsets.UTF_8));
            return new SealedKeyDocument(FORMAT, new Binary(nonce), new Binary(text));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM of the JDK refused to encrypt", e);
        }
    }

    /**
     * @param sealed {@code null} when the document has no encrypted secret
     * @throws UnreadableSecretException when the master key cannot be read or the secret was not encrypted with it for
     *     this document
     */
    public String open(String collection, String id, @Nullable SealedKeyDocument sealed) {
        if (sealed == null || sealed.v() != FORMAT) {
            throw new UnreadableSecretException("the document holds no encrypted key this server knows");
        }
        SecretKey key = masterKey.read();
        try {
            byte[] secret = cipher(Cipher.DECRYPT_MODE, key, sealed.nonce().getData(), collection, id)
                    .doFinal(sealed.text().getData());
            return new String(secret, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new UnreadableSecretException(
                    "it was encrypted with another master key than the one in " + masterKey.path()
                            + ", or the document was changed",
                    e);
        }
    }

    private static Cipher cipher(int mode, SecretKey key, byte[] nonce, String collection, String id)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD((collection + "\n" + id + "\n" + FORMAT).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
