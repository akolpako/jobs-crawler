package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class StoredDocumentAssertTest {

    private static final Document PREPARING = new Document("_id", "v1")
            .append("status", "preparing")
            .append(
                    "preparation",
                    new Document("notePath", "/notes/Example.md")
                            .append(
                                    "files",
                                    List.of(new Document("kind", "letter").append("path", "/notes/letter.pdf"))));

    @Test
    void hasField_pathInDepthAndByIndex_passes() {
        StoredDocumentAssert.assertThat(PREPARING)
                .hasField("status", "preparing")
                .hasField("preparation.notePath", "/notes/Example.md")
                .hasField("preparation.files[0].kind", "letter");
    }

    @Test
    void hasField_otherValue_failsNamingPathAndDocument() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> StoredDocumentAssert.assertThat(PREPARING)
                        .as("vacancies")
                        .hasField("preparation.files[0].kind", "cv"))
                .withMessageContaining("preparation.files[0].kind of document v1 (vacancies)");
    }

    @Test
    void hasField_indexPastTheList_failsAsMissing() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() ->
                        StoredDocumentAssert.assertThat(PREPARING).hasField("preparation.files[1].kind", "letter"))
                .withMessageContaining("<no field>");
    }

    @Test
    void hasFields_allPresent_passes() {
        StoredDocumentAssert.assertThat(PREPARING).hasFields("status", "preparation.files[0].path");
    }

    @Test
    void hasFields_missingField_failsNamingIt() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> StoredDocumentAssert.assertThat(PREPARING).hasFields("status", "rating.score"))
                .withMessageContaining("missing fields of document v1")
                .withMessageContaining("rating.score");
    }

    @Test
    void hasNoFields_absentFields_passes() {
        StoredDocumentAssert.assertThat(PREPARING).hasNoFields("rating", "preparation.cv");
    }

    @Test
    void hasNoFields_presentField_failsNamingIt() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(
                        () -> StoredDocumentAssert.assertThat(PREPARING).hasNoFields("rating", "preparation.notePath"))
                .withMessageContaining("unexpected fields of document v1")
                .withMessageContaining("preparation.notePath");
    }
}
