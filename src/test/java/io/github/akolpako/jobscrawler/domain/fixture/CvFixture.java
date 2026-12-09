package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** The PDF CV of a made-up person, not stored yet unless a version is set. */
public final class CvFixture {

    public static final String CV_ID = "cv-1";
    public static final Instant UPLOADED_AT = Instant.parse("2026-12-01T09:00:00Z");

    private String cvId = CV_ID;
    private String fileName = "alex-example-cv.pdf";
    private CvFormat format = CvFormat.PDF;
    private int size = 2048;
    private String sha256 = "a".repeat(64);
    private CvExtract extract = CvExtractFixture.create().build();
    private @Nullable CvReview review;
    private @Nullable Long version;

    private CvFixture() {}

    public static CvFixture create() {
        return new CvFixture();
    }

    public CvFixture withCvId(String cvId) {
        this.cvId = cvId;
        return this;
    }

    public CvFixture withFileName(String fileName) {
        this.fileName = fileName;
        return this;
    }

    public CvFixture withSha256(String sha256) {
        this.sha256 = sha256;
        return this;
    }

    /** A .docx with the extract of {@link CvExtractFixture#asDocx()}. */
    public CvFixture asDocx() {
        this.format = CvFormat.DOCX;
        this.fileName = "alex-example-cv.docx";
        this.extract = CvExtractFixture.create().asDocx().build();
        return this;
    }

    public CvFixture withSize(int size) {
        this.size = size;
        return this;
    }

    public CvFixture withExtract(CvExtract extract) {
        this.extract = extract;
        return this;
    }

    public CvFixture withReview(CvReview review) {
        this.review = review;
        return this;
    }

    /** As a repository returns it. */
    public CvFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public Cv build() {
        return new Cv(cvId, fileName, format, size, sha256, UPLOADED_AT, extract, review, version);
    }
}
