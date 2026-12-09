package io.github.akolpako.jobscrawler;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.springframework.core.type.filter.TypeFilter;

/**
 * Leaves out of the component scan every class that does not lie in the same class folder or jar as the
 * application, such as the test classes an IDE puts on the class path.
 */
public final class OwnClassesOnlyFilter implements TypeFilter {

    private static final String ROOT = classRoot(JobsCrawlerApplication.class);

    @Override
    public boolean match(MetadataReader reader, MetadataReaderFactory factory) throws IOException {
        return !reader.getResource().getURL().toString().startsWith(ROOT);
    }

    /** The URL of the class folder or jar entry root that holds {@code type}, ending with a slash. */
    public static String classRoot(Class<?> type) {
        String path = type.getName().replace('.', '/') + ".class";
        URL url = Objects.requireNonNull(type.getClassLoader().getResource(path), path);
        String location = url.toString();
        if (!location.endsWith(path)) {
            throw new IllegalStateException("Unexpected location of " + path + ": " + location);
        }
        return location.substring(0, location.length() - path.length());
    }
}
