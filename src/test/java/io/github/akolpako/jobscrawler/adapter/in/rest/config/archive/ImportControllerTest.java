package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.CollectionCount;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportArchiveUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class ImportControllerTest {

    private static final MediaType ZIP = MediaType.parseMediaType("application/zip");
    private static final String MANIFEST = "{\"schemaVersion\": 8, \"scope\": \"full\"}";
    private static final ImportPreview PREVIEW = new ImportPreview(
            ArchiveScope.CONFIG,
            8,
            "2026-11-27T10:00:00Z",
            List.of(new CollectionCount("settings", 1, 1), new CollectionCount("companies", 47, 330)),
            12,
            List.of("jobsch", "linkedin"),
            true);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ImportArchiveUseCase importArchive;

    @Test
    void preview_archive_returnsWhatImportReplaces() throws IOException {
        given(importArchive.preview(any())).willReturn(PREVIEW);

        assertThat(mvc.post().uri("/api/import/preview").contentType(ZIP).content(archive()))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"scope": "config", "schemaVersion": 8, "exportedAt": "2026-11-27T10:00:00Z",
                         "collections": [{"collection": "settings", "archive": 1, "stored": 1},
                                         {"collection": "companies", "archive": 47, "stored": 330}],
                         "reevaluation": 12, "switchedOnSources": ["jobsch", "linkedin"], "scheduleEnabled": true}""");
    }

    @Test
    void preview_archive_handsUnpackedFilesToUseCase() throws IOException {
        SequencedMap<String, String> seen = new LinkedHashMap<>();
        willAnswer(readsManifestInto(seen)).given(importArchive).preview(any());

        mvc.post()
                .uri("/api/import/preview")
                .contentType(ZIP)
                .content(archive())
                .exchange();

        assertThat(seen).containsExactly(Map.entry("manifest.json", MANIFEST));
    }

    @Test
    void importArchive_archive_returnsWhatWasWritten() throws IOException {
        given(importArchive.importArchive(any()))
                .willReturn(new ArchiveImport(ArchiveScope.FULL, 8, new LinkedHashMap<>(Map.of("vacancies", 2L))));

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive()))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"scope": "full", "schemaVersion": 8, "written": {"vacancies": 2}}""");
    }

    @Test
    void importArchive_invalidArchive_returnsBadRequest() throws IOException {
        given(importArchive.importArchive(any()))
                .willThrow(new InvalidArchiveException(ArchiveRefusal.COUNT_MISMATCH.with("towns.jsonl", 1, 2)));

        ProblemAssert.assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive()))
                .isProblem(HttpStatus.BAD_REQUEST, "towns.jsonl holds 1 documents, the manifest counts 2");
    }

    @Test
    void importArchive_collectionInProgress_returnsConflict() throws IOException {
        given(importArchive.importArchive(any())).willThrow(new CollectionInProgressException(List.of("run-1")));

        ProblemAssert.assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive()))
                .isProblem(HttpStatus.CONFLICT, "A collection is already running: runs run-1");
    }

    @Test
    void importArchive_fileInFolder_returnsBadRequest() throws IOException {
        byte[] nested = ZipFiles.zip(Map.of("backup/manifest.json", MANIFEST));

        ProblemAssert.assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(nested))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "The archive holds 'backup/manifest.json': only files at the top of the archive are read");
    }

    @Test
    void importArchive_otherContentType_returnsUnsupportedMediaType() throws IOException {
        assertThat(mvc.post()
                        .uri("/api/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(archive()))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    private static byte[] archive() throws IOException {
        return ZipFiles.zip(Map.of("manifest.json", MANIFEST));
    }

    private static Answer<ImportPreview> readsManifestInto(SequencedMap<String, String> seen) {
        return invocation -> {
            Path directory = invocation.getArgument(0);
            seen.put("manifest.json", Files.readString(directory.resolve("manifest.json")));
            return PREVIEW;
        };
    }
}
