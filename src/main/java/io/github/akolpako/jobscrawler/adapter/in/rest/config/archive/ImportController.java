package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import io.github.akolpako.jobscrawler.application.port.in.config.ImportArchiveUseCase;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Imports an archive the export wrote, sent as the {@code application/zip} body. The server keeps nothing between
 * the preview and the import: the client sends the archive again to import it.
 */
@RestController
@RequestMapping("/api/import")
class ImportController {

    private static final String ZIP = "application/zip";

    private final ImportArchiveUseCase importArchive;

    ImportController(ImportArchiveUseCase importArchive) {
        this.importArchive = importArchive;
    }

    /** What the import would replace; 400 for an archive it would refuse. */
    @PostMapping(path = "/preview", consumes = ZIP)
    ImportPreviewResponse preview(HttpServletRequest request) throws IOException {
        try (UploadedArchive archive = UploadedArchive.unpack(request.getInputStream())) {
            return ImportPreviewResponse.from(importArchive.preview(archive.directory()));
        }
    }

    /** 400 for an archive that cannot be imported, 409 while a collection runs ({@code full} only). */
    @PostMapping(consumes = ZIP)
    ImportResponse importArchive(HttpServletRequest request) throws IOException {
        try (UploadedArchive archive = UploadedArchive.unpack(request.getInputStream())) {
            return ImportResponse.from(importArchive.importArchive(archive.directory()));
        }
    }
}
