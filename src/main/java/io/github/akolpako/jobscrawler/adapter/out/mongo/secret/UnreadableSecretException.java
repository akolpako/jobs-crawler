package io.github.akolpako.jobscrawler.adapter.out.mongo.secret;

import org.jspecify.annotations.Nullable;

/**
 * The master key or a secret encrypted with it cannot be read. The message names the file, the reason and what to do;
 * neither it nor its cause holds a part of the file or of the secret.
 */
public final class UnreadableSecretException extends IllegalStateException {

    UnreadableSecretException(String message) {
        this(message, null);
    }

    UnreadableSecretException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
