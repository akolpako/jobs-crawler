package io.github.akolpako.jobscrawler.adapter.out.source;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.core.io.ClassPathResource;

/** The logo files of {@code src/test/resources/logos}; their origin is in {@code SOURCES.md} there. */
final class LogoFiles {

    private LogoFiles() {}

    static byte[] read(String name) {
        try {
            return new ClassPathResource("logos/" + name).getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
