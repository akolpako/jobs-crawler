package io.github.akolpako.jobscrawler.adapter.out.source;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.core.io.ClassPathResource;

/** The home pages of {@code src/test/resources/homepages}; what they stand for is in {@code SOURCES.md} there. */
final class HomePageFiles {

    private HomePageFiles() {}

    static byte[] read(String name) {
        try {
            return new ClassPathResource("homepages/" + name).getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
