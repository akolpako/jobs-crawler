package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The one CV of the user; the bytes of its file lie in {@code cv_files} under {@code cvId}. Neither export carries it:
 * it holds the name and the contacts of the user.
 */
@Document(CvDocument.COLLECTION)
record CvDocument(
        @Id String id,
        String cvId,
        String fileName,
        String format,
        int size,
        String sha256,
        Instant uploadedAt,
        ExtractDocument extract,
        @Version @Nullable Long version) {

    static final String COLLECTION = "cv";

    /** The collection holds this one document, so two CVs cannot appear. */
    static final String ID = "cv";

    static CvDocument from(Cv cv) {
        return new CvDocument(
                ID,
                cv.cvId(),
                cv.fileName(),
                Keys.of(cv.format()),
                cv.size(),
                cv.sha256(),
                cv.uploadedAt(),
                ExtractDocument.from(cv.extract()),
                cv.version());
    }

    Cv toDomain() {
        return new Cv(
                cvId,
                fileName,
                Keys.parse(CvFormat.class, format),
                size,
                sha256,
                uploadedAt,
                extract.toDomain(),
                version);
    }

    /** @param pages {@code null} for a .docx */
    record ExtractDocument(
            String text,
            @Nullable Integer pages,
            @Nullable List<Integer> pagesWithoutText,
            int unmapped,
            @Nullable List<FontDocument> fonts,
            int pictures,
            int columns,
            int tables,
            int textBoxes,
            @Nullable String header,
            @Nullable String footer,
            boolean copyProtected,
            @Nullable String language) {

        static ExtractDocument from(CvExtract extract) {
            return new ExtractDocument(
                    extract.text(),
                    extract.pages(),
                    extract.pagesWithoutText(),
                    extract.unmapped(),
                    extract.fonts().stream().map(FontDocument::from).toList(),
                    extract.pictures(),
                    extract.columns(),
                    extract.tables(),
                    extract.textBoxes(),
                    extract.header(),
                    extract.footer(),
                    extract.copyProtected(),
                    extract.language());
        }

        CvExtract toDomain() {
            return new CvExtract(
                    text,
                    pages,
                    pagesWithoutText == null ? List.of() : pagesWithoutText,
                    unmapped,
                    fonts == null
                            ? List.of()
                            : fonts.stream().map(FontDocument::toDomain).toList(),
                    pictures,
                    columns,
                    tables,
                    textBoxes,
                    header == null ? "" : header,
                    footer == null ? "" : footer,
                    copyProtected,
                    language);
        }
    }

    record FontDocument(String name, boolean embedded) {

        static FontDocument from(CvFont font) {
            return new FontDocument(font.name(), font.embedded());
        }

        CvFont toDomain() {
            return new CvFont(name, embedded);
        }
    }
}
