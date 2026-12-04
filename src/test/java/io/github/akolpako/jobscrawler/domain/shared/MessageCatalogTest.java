package io.github.akolpako.jobscrawler.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MessageCatalogTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)[^}]*}");
    private static final Pattern CYRILLIC = Pattern.compile("\\p{IsCyrillic}");
    private static final Pattern LATIN = Pattern.compile("[A-Za-z]");

    private static final List<MessageKey> KEYS = new ClassFileImporter()
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackages("io.github.akolpako.jobscrawler")
                    .stream()
                    .filter(JavaClass::isEnum)
                    .filter(javaClass -> javaClass.isAssignableTo(MessageKey.class))
                    .map(JavaClass::reflect)
                    .flatMap(type -> Arrays.stream(type.getEnumConstants()))
                    .map(MessageKey.class::cast)
                    .toList();

    @Test
    void keys_ofAllEnums_areUnique() {
        assertThat(KEYS).extracting(MessageKey::key).doesNotHaveDuplicates().isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"messages.properties", "messages_ru.properties", "messages_de.properties"})
    void file_holdsExactlyTheKeysOfTheEnums(String file) {
        assertThat(templates(file).keySet())
                .containsExactlyInAnyOrderElementsOf(
                        KEYS.stream().map(MessageKey::key).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"messages_ru.properties", "messages_de.properties"})
    void translation_hasThePlaceholdersOfEnglish(String file) {
        Map<String, Set<String>> english = placeholders("messages.properties");

        assertThat(placeholders(file)).isEqualTo(english);
    }

    @ParameterizedTest
    @ValueSource(strings = {"messages.properties", "messages_ru.properties", "messages_de.properties"})
    void template_isAMessageFormatPattern(String file) {
        assertThat(templates(file).values())
                .allSatisfy(template ->
                        assertThatCode(() -> new MessageFormat(template)).doesNotThrowAnyException());
    }

    @Test
    void russian_isWrittenInCyrillic() {
        assertThat(templates("messages_ru.properties"))
                .allSatisfy(
                        (key, template) -> assertThat(CYRILLIC.matcher(template).find()
                                        || !LATIN.matcher(template).find())
                                .as(key)
                                .isTrue());
    }

    private static Map<String, Set<String>> placeholders(String file) {
        return templates(file).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> numbersIn(entry.getValue())));
    }

    private static Set<String> numbersIn(String template) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        return matcher.results().map(result -> result.group(1)).collect(Collectors.toSet());
    }

    private static Map<String, String> templates(String file) {
        Properties properties = new Properties();
        try (InputStream in = MessageCatalogTest.class.getResourceAsStream("/i18n/" + file)) {
            assertThat(in).as(file).isNotNull();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return properties.stringPropertyNames().stream()
                .collect(Collectors.toMap(Function.identity(), properties::getProperty));
    }
}
