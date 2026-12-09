package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CriteriaDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;
import org.bson.Document;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.stereotype.Component;

/**
 * Reads an unpacked archive: {@code manifest.json} and one {@code <collection>.jsonl} per collection, one document
 * per line in MongoDB Extended JSON.
 *
 * <p>Lives next to the repositories because archive documents are the stored documents: they are mapped by the same
 * document classes and validated by the same domain constructors.
 *
 * <p>Manifest:
 * <pre>{@code {"schemaVersion": 4, "scope": "config", "exportedAt": "2026-11-14T10:00:00Z",
 *  "counts": {"sources": 3, "settings": 1}}}</pre>
 * Every collection in {@code counts} or with a {@code .jsonl} file must be one this server reads, and each file must
 * hold exactly the counted number of documents. Blank lines are skipped. {@code exportedAt} is informational.
 * An archive of any schema up to this server's reads the same: the schema steps so far change only what a
 * {@code config} archive leaves out (versions, name keys, vacancies).
 *
 * <p>{@code settings} must hold one document and {@code criteria} at most one, the active version; its {@code _id}
 * and {@code createdAt} are ignored, because saving the criteria makes a new version. Companies are read without ids
 * and briefs, and no two may share a name or an alias as the archive's {@code companySuffixes} compare them.
 */
@Component
class JsonlConfigArchiveReader implements ConfigArchiveReader {

    static final String MANIFEST = ManifestFile.NAME;
    static final String CONFIG_SCOPE = "config";

    private static final String EXTENSION = ".jsonl";
    private static final Set<String> COLLECTIONS = Set.of(
            SourceConfigDocument.COLLECTION,
            SettingsDocument.COLLECTION,
            CriteriaDocument.COLLECTION,
            CompanyDocument.COLLECTION);

    private final MongoConverter converter;

    JsonlConfigArchiveReader(MongoConverter converter) {
        this.converter = converter;
    }

    @Override
    public ConfigArchive read(Path directory) {
        if (!Files.isDirectory(directory)) {
            throw new InvalidArchiveException(ArchiveRefusal.DIRECTORY_NOT_FOUND.with(directory.toString()));
        }
        Map<String, Long> counts = readManifest(directory);
        checkCollections(directory, counts);

        List<SourceConfig> sources = readCollection(
                directory,
                SourceConfigDocument.COLLECTION,
                counts,
                document -> converter.read(SourceConfigDocument.class, document).toDomain());
        List<Settings> settings = readCollection(
                directory,
                SettingsDocument.COLLECTION,
                counts,
                document -> converter.read(SettingsDocument.class, document).toDomain());
        List<Criteria> criteria = readCollection(
                directory,
                CriteriaDocument.COLLECTION,
                counts,
                document -> converter.read(CriteriaDocument.class, document).toCriteria());
        List<Company> companies = readCollection(
                directory,
                CompanyDocument.COLLECTION,
                counts,
                document -> converter.read(CompanyDocument.class, document).toConfig());

        checkUniqueIds(sources, directory);
        if (settings.size() != 1) {
            throw new InvalidArchiveException(ArchiveRefusal.ONE_SETTINGS.with(
                    file(directory, SettingsDocument.COLLECTION).toString(), settings.size()));
        }
        if (criteria.size() > 1) {
            throw new InvalidArchiveException(ArchiveRefusal.ONE_CRITERIA.with(
                    file(directory, CriteriaDocument.COLLECTION).toString(), criteria.size()));
        }
        checkUniqueCompanies(companies, settings.getFirst().companyNames(), directory);
        Criteria active = criteria.isEmpty() ? null : criteria.getFirst();
        return new ConfigArchive(sources, settings.getFirst(), active, companies);
    }

    private static Map<String, Long> readManifest(Path directory) {
        ArchiveManifest manifest = ManifestFile.read(directory);
        if (manifest.scope() != ArchiveScope.CONFIG) {
            throw new InvalidArchiveException(ArchiveRefusal.CONFIG_SCOPE.with(
                    directory.resolve(MANIFEST).toString(),
                    CONFIG_SCOPE,
                    manifest.scope().key()));
        }
        return manifest.counts();
    }

    private static void checkCollections(Path directory, Map<String, Long> counts) {
        Set<String> collections = new TreeSet<>(counts.keySet());
        collections.addAll(collectionFiles(directory));
        collections.removeAll(COLLECTIONS);
        if (!collections.isEmpty()) {
            throw new InvalidArchiveException(ArchiveRefusal.UNSUPPORTED_COLLECTIONS.with(
                    directory.toString(), collections.toString(), new TreeSet<>(COLLECTIONS).toString()));
        }
    }

    private static <T> List<T> readCollection(
            Path directory, String collection, Map<String, Long> counts, Function<Document, T> mapper) {
        Path path = file(directory, collection);
        List<T> result = new ArrayList<>();
        if (Files.exists(path)) {
            List<String> lines = readString(path).lines().toList();
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index);
                if (line.isBlank()) {
                    continue;
                }
                int number = index + 1;
                try {
                    result.add(mapper.apply(parse(line, path, number)));
                } catch (InvalidArchiveException e) {
                    throw e;
                } catch (RuntimeException e) {
                    throw new InvalidArchiveException(
                            ArchiveRefusal.LINE.with(path.toString(), number, ArchiveRefusal.reason(e)), e);
                }
            }
        }
        long expected = counts.getOrDefault(collection, 0L);
        if (result.size() != expected) {
            throw new InvalidArchiveException(
                    ArchiveRefusal.COUNT_MISMATCH.with(path.toString(), result.size(), expected));
        }
        return result;
    }

    private static void checkUniqueIds(List<SourceConfig> sources, Path directory) {
        Set<String> ids = new HashSet<>();
        for (SourceConfig source : sources) {
            if (!ids.add(source.id())) {
                throw new InvalidArchiveException(ArchiveRefusal.SOURCE_TWICE.with(
                        file(directory, SourceConfigDocument.COLLECTION).toString(), source.id()));
            }
        }
    }

    private static void checkUniqueCompanies(List<Company> companies, CompanyNames names, Path directory) {
        for (int index = 0; index < companies.size(); index++) {
            Company company = companies.get(index);
            for (Company earlier : companies.subList(0, index)) {
                List<String> clashing = Stream.concat(Stream.of(company.name()), company.aliases().stream())
                        .filter(name -> earlier.knownAs(name, names))
                        .toList();
                if (!clashing.isEmpty()) {
                    throw new InvalidArchiveException(ArchiveRefusal.COMPANY_TWICE.with(
                            file(directory, CompanyDocument.COLLECTION).toString(),
                            company.name(),
                            earlier.name(),
                            clashing.toString()));
                }
            }
        }
    }

    private static Set<String> collectionFiles(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            Set<String> collections = new HashSet<>();
            files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(EXTENSION))
                    .forEach(name -> collections.add(name.substring(0, name.length() - EXTENSION.length())));
            return collections;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory, e);
        }
    }

    private static Document parse(String json, Path path, int number) {
        try {
            return Document.parse(json);
        } catch (RuntimeException e) {
            throw new InvalidArchiveException(
                    ArchiveRefusal.NOT_JSON_LINE.with(path.toString(), number, String.valueOf(e.getMessage())), e);
        }
    }

    private static String readString(Path path) {
        if (!Files.isRegularFile(path)) {
            throw new InvalidArchiveException(ArchiveRefusal.FILE_NOT_FOUND.with(path.toString()));
        }
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }

    private static Path file(Path directory, String collection) {
        return directory.resolve(collection + EXTENSION);
    }
}
