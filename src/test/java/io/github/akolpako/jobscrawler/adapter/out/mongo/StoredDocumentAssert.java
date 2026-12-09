package io.github.akolpako.jobscrawler.adapter.out.mongo;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;
import org.bson.Document;

/**
 * A raw Mongo document. Fields are named by a path of keys joined by dots, with an index after a list:
 * {@code "preparation.files[0].kind"}.
 */
public final class StoredDocumentAssert extends AbstractAssert<StoredDocumentAssert, Document> {

    private static final Pattern STEP = Pattern.compile("(\\w+)(?:\\[(\\d+)])?");

    private enum Absent {
        NO_FIELD;

        @Override
        public String toString() {
            return "<no field>";
        }
    }

    private StoredDocumentAssert(Document actual) {
        super(actual, StoredDocumentAssert.class);
    }

    public static StoredDocumentAssert assertThat(Document actual) {
        return new StoredDocumentAssert(actual);
    }

    public StoredDocumentAssert hasField(String path, Object expected) {
        isNotNull();
        Assertions.assertThat(valueAt(path)).as("%s of %s", path, subject()).isEqualTo(expected);
        return this;
    }

    public StoredDocumentAssert hasFields(String... paths) {
        isNotNull();
        Assertions.assertThat(Arrays.stream(paths)
                        .filter(path -> valueAt(path) == Absent.NO_FIELD)
                        .toList())
                .as("missing fields of %s", subject())
                .isEmpty();
        return this;
    }

    public StoredDocumentAssert hasNoFields(String... paths) {
        isNotNull();
        Assertions.assertThat(Arrays.stream(paths)
                        .filter(path -> valueAt(path) != Absent.NO_FIELD)
                        .toList())
                .as("unexpected fields of %s", subject())
                .isEmpty();
        return this;
    }

    private Object valueAt(String path) {
        Object current = actual;
        for (String step : path.split("\\.")) {
            Matcher matcher = STEP.matcher(step);
            if (!matcher.matches()) {
                throw new IllegalArgumentException("Not a field path: " + path);
            }
            if (!(current instanceof Document document) || !document.containsKey(matcher.group(1))) {
                return Absent.NO_FIELD;
            }
            current = document.get(matcher.group(1));
            String index = matcher.group(2);
            if (index != null) {
                if (!(current instanceof List<?> list) || Integer.parseInt(index) >= list.size()) {
                    return Absent.NO_FIELD;
                }
                current = list.get(Integer.parseInt(index));
            }
        }
        return current;
    }

    private String subject() {
        String self = "document " + actual.get("_id");
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
