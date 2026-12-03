package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The curl-impersonate binary that sends the requests of LinkedIn.
 *
 * @param path absolute path of the binary
 * @param target the browser profile whose TLS and HTTP/2 the requests carry
 * @param caBundle file of trusted certificates; {@code null} for the default of the build
 */
@ConfigurationProperties("jobs.linkedin.curl")
public record CurlImpersonateProperties(
        String path, String target, @Nullable String caBundle) {

    static final String DEFAULT_PATH = "/usr/local/bin/curl-impersonate";
    static final String DEFAULT_TARGET = "chrome152_macos";

    /** A blank or missing value takes the default; the binder passes {@code null} for a property not set. */
    public CurlImpersonateProperties(@Nullable String path, @Nullable String target, @Nullable String caBundle) {
        this.path = orDefault(path, DEFAULT_PATH);
        this.target = orDefault(target, DEFAULT_TARGET);
        this.caBundle = caBundle == null || caBundle.isBlank() ? null : caBundle;
    }

    private static String orDefault(@Nullable String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
