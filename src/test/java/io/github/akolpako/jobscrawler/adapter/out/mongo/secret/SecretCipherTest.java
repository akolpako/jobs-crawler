package io.github.akolpako.jobscrawler.adapter.out.mongo.secret;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.mongo.SealedKeyDocument;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import java.nio.file.Path;
import org.bson.types.Binary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SecretCipherTest {

    private static final String COLLECTION = "model_keys";
    private static final String ID = "anthropic";

    @TempDir
    private Path secrets;

    private SecretCipher cipher;

    @BeforeEach
    void startServer() {
        cipher = cipherWith("master.key");
    }

    private SecretCipher cipherWith(String file) {
        return new SecretCipher(new MasterKeyFile(new SecretProperties(secrets.resolve(file))));
    }

    private static Binary withLastByteChanged(Binary text) {
        byte[] changed = text.getData().clone();
        changed[changed.length - 1] ^= 1;
        return new Binary(changed);
    }

    @Test
    void open_sealed_givesTheSecret() {
        SealedKeyDocument sealed = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);

        String opened = cipher.open(COLLECTION, ID, sealed);

        assertThat(opened).isEqualTo(ModelKeyFixture.KEY);
    }

    @Test
    void seal_sameSecretTwice_differsInNonceAndText() {
        SealedKeyDocument first = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);

        SealedKeyDocument second = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);

        assertThat(second.nonce()).isNotEqualTo(first.nonce());
        assertThat(second.text()).isNotEqualTo(first.text());
    }

    @Test
    void open_changedByte_refuses() {
        SealedKeyDocument sealed = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);
        SealedKeyDocument changed =
                new SealedKeyDocument(sealed.v(), sealed.nonce(), withLastByteChanged(sealed.text()));

        assertThatThrownBy(() -> cipher.open(COLLECTION, ID, changed)).isInstanceOf(UnreadableSecretException.class);
    }

    @Test
    void open_inAnotherDocument_refuses() {
        SealedKeyDocument sealed = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);

        assertThatThrownBy(() -> cipher.open(COLLECTION, "other", sealed))
                .isInstanceOf(UnreadableSecretException.class);
    }

    @Test
    void open_anotherMasterKey_refusesWithItsPath() {
        SealedKeyDocument sealed = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);
        SecretCipher other = cipherWith("other.key");
        other.seal(COLLECTION, ID, ModelKeyFixture.KEY);

        assertThatThrownBy(() -> other.open(COLLECTION, ID, sealed))
                .isInstanceOf(UnreadableSecretException.class)
                .hasMessageContaining(secrets.resolve("other.key").toString());
    }

    @Test
    void open_unknownFormat_refuses() {
        SealedKeyDocument sealed = cipher.seal(COLLECTION, ID, ModelKeyFixture.KEY);
        SealedKeyDocument later = new SealedKeyDocument(2, sealed.nonce(), sealed.text());

        assertThatThrownBy(() -> cipher.open(COLLECTION, ID, later)).isInstanceOf(UnreadableSecretException.class);
    }

    @Test
    void open_noSealedSecret_refuses() {
        assertThatThrownBy(() -> cipher.open(COLLECTION, ID, null)).isInstanceOf(UnreadableSecretException.class);
    }
}
