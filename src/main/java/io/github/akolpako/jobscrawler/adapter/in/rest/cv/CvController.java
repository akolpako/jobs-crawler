package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFile;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.CvUpload;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The one CV of the user: its upload, replacement, deletion, its text as read and its file as uploaded. */
@RestController
@RequestMapping("/api/cv")
class CvController {

    static final MediaType DOCX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private final ManageCvUseCase cvs;
    private final CheckCvUseCase checks;
    private final AdviseCvUseCase advice;

    CvController(ManageCvUseCase cvs, CheckCvUseCase checks, AdviseCvUseCase advice) {
        this.cvs = cvs;
        this.checks = checks;
        this.advice = advice;
    }

    @GetMapping
    CvResponse get() {
        return CvResponse.of(cvs.cv(), checks, advice);
    }

    /** Without {@code version} only the first upload; a replacement sends the version it read, 409 when stale. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CvResponse upload(@RequestParam("file") MultipartFile file, @RequestParam(required = false) @Nullable Long version)
            throws IOException {
        if (file.getSize() > CvUpload.MAX_BYTES) {
            throw new InvalidValueException(CvRefusal.TOO_LARGE.with(CvUpload.MAX_MEGABYTES));
        }
        String name = Objects.requireNonNullElse(file.getOriginalFilename(), "");
        return CvResponse.of(Optional.of(cvs.upload(new CvUpload(name, file.getBytes()), version)), checks, advice);
    }

    /** Starts the general recommendations in the background; 409 while a call for them goes. */
    @PostMapping("/review")
    @ResponseStatus(HttpStatus.ACCEPTED)
    CvAdviceStartedBody review() {
        return new CvAdviceStartedBody(advice.startReview());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@RequestParam long version) {
        cvs.delete(version);
    }

    @GetMapping("/text")
    CvTextBody text() {
        return CvTextBody.from(cvs.require());
    }

    /**
     * The file as uploaded, with the type of the format the server found in it: a PDF to show in the browser, a .docx
     * to download. The name keeps letters, digits and {@code ._-} only.
     */
    @GetMapping("/file")
    ResponseEntity<byte[]> file() {
        CvFile file = cvs.file();
        boolean pdf = file.format() == CvFormat.PDF;
        ContentDisposition disposition = (pdf ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(safeName(file.fileName()))
                .build();
        return ResponseEntity.ok()
                .contentType(pdf ? MediaType.APPLICATION_PDF : DOCX)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.bytes());
    }

    static String safeName(String fileName) {
        String safe = fileName.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        return safe.isEmpty() ? "cv" : safe;
    }
}
