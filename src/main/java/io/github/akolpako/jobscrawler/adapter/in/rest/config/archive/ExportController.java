package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigExport;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportConfigUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportFullUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Archives to download. A {@code config} archive is a zip of the files a preset directory holds: unpacked,
 * it is a preset. A {@code full} archive holds the whole database and is streamed as it is read.
 */
@RestController
@RequestMapping("/api/export")
class ExportController {

    static final String CONFIG = "config";
    static final String FULL = "full";
    private static final String ZIP = "application/zip";

    private final ExportConfigUseCase exportConfig;
    private final ExportFullUseCase exportFull;
    private final PipelineCalendar calendar;

    ExportController(ExportConfigUseCase exportConfig, ExportFullUseCase exportFull, PipelineCalendar calendar) {
        this.exportConfig = exportConfig;
        this.exportFull = exportFull;
        this.calendar = calendar;
    }

    /** 400 for a scope other than {@code config} and {@code full}; 409 while the database has no settings. */
    @GetMapping
    ResponseEntity<byte[]> export(@RequestParam String scope) {
        if (!CONFIG.equals(scope)) {
            throw new InvalidRequestException(RestRefusal.UNKNOWN_SCOPE.with(scope, CONFIG, FULL));
        }
        ConfigExport export = exportConfig.exportConfig();
        String name =
                "jobs-config-" + export.exportedAt().atZone(calendar.zone()).toLocalDate() + ".zip";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ZIP))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name).build().toString())
                .body(zip(export));
    }

    /**
     * Written straight into the response, without holding the archive in memory. A failure on the way cuts the zip
     * off before its manifest, so an import does not take it.
     */
    @GetMapping(params = "scope=" + FULL)
    void exportFull(HttpServletResponse response) throws IOException {
        response.setContentType(ZIP);
        response.setHeader(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment()
                        .filename("jobs-full-" + calendar.today() + ".zip")
                        .build()
                        .toString());
        try (ZipOutputStream zip =
                new ZipOutputStream(new BufferedOutputStream(response.getOutputStream()), StandardCharsets.UTF_8)) {
            exportFull.exportFull(new ZipArchiveSink(zip));
        }
    }

    private static byte[] zip(ConfigExport export) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (var file : export.files().entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot pack the archive", e);
        }
        return bytes.toByteArray();
    }
}
