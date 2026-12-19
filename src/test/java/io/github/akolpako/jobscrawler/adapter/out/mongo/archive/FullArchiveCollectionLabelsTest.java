package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FullArchiveCollectionLabelsTest {

    private static final Path CATALOGS = Path.of("ui", "src", "app", "i18n");
    private static final Pattern COLLECTIONS_OF_CATALOG = Pattern.compile("\\bcollections: \\{([^}]*)\\}");
    private static final Pattern LABELLED = Pattern.compile("(\\w+): '[^']+'");

    @ParameterizedTest
    @ValueSource(strings = {"en", "de", "ru"})
    void collections_catalogOfInterface_labelsEveryCollectionOfFullArchive(String language) throws IOException {
        assertThat(labelled(language)).containsAll(JsonlFullArchiveWriter.COLLECTIONS);
    }

    private static List<String> labelled(String language) throws IOException {
        Matcher block = COLLECTIONS_OF_CATALOG.matcher(Files.readString(CATALOGS.resolve(language + ".ts")));
        assertThat(block.find()).as("the collections of %s.ts", language).isTrue();
        return LABELLED.matcher(block.group(1))
                .results()
                .map(label -> label.group(1))
                .toList();
    }
}
