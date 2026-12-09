package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CriteriaDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveWriter;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;
import java.util.stream.Collectors;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.stereotype.Component;

/**
 * Writes the archive {@link JsonlConfigArchiveReader} reads: the same document classes, one document per line in
 * relaxed Extended JSON, without {@code _class} and the versions of the store. Companies go without {@code _id},
 * {@code nameKey} and briefs, the criteria without their version number and date: a load assigns them anew.
 */
@Component
class JsonlConfigArchiveWriter implements ConfigArchiveWriter {

    private static final JsonWriterSettings LINE =
            JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build();
    private static final JsonWriterSettings INDENTED = JsonWriterSettings.builder()
            .outputMode(JsonMode.RELAXED)
            .indent(true)
            .build();
    private static final String EXTENSION = ".jsonl";
    private static final String CLASS = "_class";
    private static final String VERSION = "version";

    private final MongoConverter converter;

    JsonlConfigArchiveWriter(MongoConverter converter) {
        this.converter = converter;
    }

    @Override
    public SequencedMap<String, String> write(ConfigArchive archive, int schemaVersion, Instant exportedAt) {
        Criteria criteria = archive.criteria();
        SequencedMap<String, List<Document>> collections = new LinkedHashMap<>();
        collections.put(
                SourceConfigDocument.COLLECTION,
                archive.sources().stream()
                        .map(source -> document(SourceConfigDocument.from(source)))
                        .toList());
        collections.put(SettingsDocument.COLLECTION, List.of(document(SettingsDocument.from(archive.settings()))));
        collections.put(
                CriteriaDocument.COLLECTION,
                criteria == null ? List.of() : List.of(document(CriteriaDocument.from(criteria))));
        collections.put(
                CompanyDocument.COLLECTION,
                archive.companies().stream().map(this::company).toList());

        Document counts = new Document();
        collections.forEach((collection, documents) -> counts.put(collection, documents.size()));
        Document manifest = new Document("schemaVersion", schemaVersion)
                .append("scope", JsonlConfigArchiveReader.CONFIG_SCOPE)
                .append("exportedAt", exportedAt.toString())
                .append("counts", counts);

        SequencedMap<String, String> files = new LinkedHashMap<>();
        files.put(JsonlConfigArchiveReader.MANIFEST, manifest.toJson(INDENTED) + "\n");
        collections.forEach((collection, documents) -> {
            if (!documents.isEmpty()) {
                files.put(
                        collection + EXTENSION,
                        documents.stream()
                                .map(document -> document.toJson(LINE) + "\n")
                                .collect(Collectors.joining()));
            }
        });
        return files;
    }

    private Document company(Company company) {
        Document document = document(CompanyDocument.from(company, null));
        document.remove("nameKey");
        document.remove("brief");
        document.remove("logo");
        return document;
    }

    private Document document(Object source) {
        Document document = new Document();
        converter.write(source, document);
        document.remove(CLASS);
        document.remove(VERSION);
        return document;
    }
}
