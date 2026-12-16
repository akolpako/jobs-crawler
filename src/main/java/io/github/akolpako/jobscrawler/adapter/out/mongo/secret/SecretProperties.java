package io.github.akolpako.jobscrawler.adapter.out.mongo.secret;

import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from {@code jobs.secrets.file}, which the environment variable {@code JOBS_SECRETS_FILE} sets.
 *
 * @param file the file of the master key; the server creates it when it is first needed
 */
@ConfigurationProperties("jobs.secrets")
public record SecretProperties(Path file) {

    public SecretProperties(@Nullable Path file) {
        if (file == null || file.toString().isBlank()) {
            throw new IllegalArgumentException("jobs.secrets.file (JOBS_SECRETS_FILE) names no file");
        }
        this.file = file.toAbsolutePath().normalize();
    }
}
