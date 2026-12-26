package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvAdviceRunningException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFile;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.ReviewedCv;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.CvUpload;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvReviewFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class CvControllerTest {

    private static final String MISSING = "No CV is uploaded";
    private static final String CHANGED = "The CV changed since it was read: read it again";
    private static final String TOO_LARGE = "The file is larger than 5 MB";
    private static final byte[] PDF_BYTES = "%PDF-1.7 made-up".getBytes(StandardCharsets.US_ASCII);
    private static final Cv STORED = CvFixture.create()
            .withExtract(CvExtractFixture.create()
                    .withText("Alex Example Java engineer")
                    .withPages(2, List.of(2))
                    .build())
            .withVersion(3L)
            .build();
    private static final List<CvFinding> PROTECTED = List.of(new CvFinding.CopyProtection(true));
    private static final String STORED_JSON = """
            {"cv": {"cvId": "cv-1", "fileName": "alex-example-cv.pdf", "format": "pdf", "size": 2048,
             "pages": 2, "words": 4, "language": "en", "uploadedAt": "2026-12-01T09:00:00Z", "version": 3,
             "findings": [
              {"key": "copy_protection", "severity": "warn", "level": null, "chars": null, "pagesWithoutText": [],
               "unmapped": null, "email": null, "phone": null, "linkedin": null, "found": [], "missing": [],
               "formats": [], "ranges": null, "descending": null, "pages": null, "words": null, "fonts": [],
               "count": null, "columns": null, "tables": null, "textBoxes": null, "examples": [], "size": null,
               "language": null, "vacancyLanguage": null, "source": null, "keywords": [], "role": null}],
             "review": {"state": "done", "runId": "run-1", "at": "2026-12-01T09:05:00Z", "by": "built_in",
              "model": "claude-sonnet-5-5", "provider": "anthropic", "costUsd": 0.04, "reason": null,
              "recommendations": [{"area": "headline", "priority": "high",
               "cvQuote": "Senior Java Engineer at Example Systems AG", "problem": "The headline names no skill",
               "suggestion": "Name your main skill next to your role"}]}},
             "advice": {"canRun": true, "blockedBy": null, "provider": "anthropic", "estimateUsd": 0.05}}""";
    private static final String NO_CV_JSON = """
            {"cv": null, "advice": {"canRun": false, "blockedBy": "no_text", "provider": "anthropic", "estimateUsd": 0.05}}""";
    private static final CvReviewView DONE = new CvReviewView(
            new AdviceProgress.Idle(),
            CvReviewFixture.create().build(),
            new BigDecimal("0.04"),
            ProviderKind.ANTHROPIC);
    private static final BigDecimal ESTIMATE = new BigDecimal("0.05");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ManageCvUseCase cvs;

    @Autowired
    private CheckCvUseCase checks;

    @Autowired
    private AdviseCvUseCase advice;

    @BeforeEach
    void adviceDoneAndPossible() {
        given(advice.reviewed()).willReturn(Optional.of(new ReviewedCv(STORED, DONE)));
        given(advice.availability(AiTask.CV_REVIEW, STORED))
                .willReturn(new AdviceAvailability(null, ProviderKind.ANTHROPIC, ESTIMATE));
        given(advice.availability(AiTask.CV_REVIEW, null))
                .willReturn(
                        new AdviceAvailability(AdviceAvailability.Blocker.NO_TEXT, ProviderKind.ANTHROPIC, ESTIMATE));
    }

    @Test
    void get_none_returnsNullCv() {
        given(advice.reviewed()).willReturn(Optional.empty());

        assertThat(mvc.get().uri("/api/cv")).hasStatusOk().bodyJson().isStrictlyEqualTo(NO_CV_JSON);
    }

    @Test
    void get_stored_returnsItWithFindingsWithoutText() {
        given(checks.findings(STORED)).willReturn(PROTECTED);

        assertThat(mvc.get().uri("/api/cv")).hasStatusOk().bodyJson().isStrictlyEqualTo(STORED_JSON);
    }

    @Nested
    class Review {

        @Test
        void postReview_started_returnsAcceptedWithRun() {
            given(advice.startReview()).willReturn("run-5");

            assertThat(mvc.post().uri("/api/cv/review"))
                    .hasStatus(HttpStatus.ACCEPTED)
                    .bodyJson()
                    .isStrictlyEqualTo("{\"runId\": \"run-5\"}");
        }

        @Test
        void postReview_agentPrepares_returnsConflict() {
            given(advice.startReview()).willThrow(new IllegalTransitionException(CvRefusal.BY_AGENT.with()));

            ProblemAssert.assertThat(mvc.post().uri("/api/cv/review").exchange())
                    .isProblem(
                            HttpStatus.CONFLICT,
                            "The preparation is set to the agent: run /jobs prepare in Claude Code, or switch it to the API "
                                    + "in Settings → AI");
        }

        @Test
        void postReview_callGoing_returnsConflictWithRuns() {
            given(advice.startReview()).willThrow(new CvAdviceRunningException(List.of("run-4")));

            MvcTestResult result = mvc.post().uri("/api/cv/review").exchange();

            ProblemAssert.assertThat(result)
                    .isProblem(HttpStatus.CONFLICT, "Recommendations for this target are being written already: run-4");
            assertThat(result).bodyJson().extractingPath("$.runIds").isEqualTo(List.of("run-4"));
        }

        @Test
        void postReview_adviceOff_returnsBadRequest() {
            given(advice.startReview()).willThrow(new InvalidValueException(CvRefusal.ADVICE_OFF.with()));

            ProblemAssert.assertThat(mvc.post().uri("/api/cv/review"))
                    .isProblem(
                            HttpStatus.BAD_REQUEST,
                            "CV advice is off in Settings → AI: the CV is not sent to a provider");
        }

        @Test
        void postReview_noCv_returnsNotFound() {
            given(advice.startReview()).willThrow(new CvMissingException());

            ProblemAssert.assertThat(mvc.post().uri("/api/cv/review")).isProblem(HttpStatus.NOT_FOUND, MISSING);
        }
    }

    @Nested
    class Upload {

        @Test
        void post_first_uploadsWithoutVersion() {
            given(cvs.upload(any(), isNull())).willReturn(STORED);
            given(checks.findings(STORED)).willReturn(PROTECTED);

            assertThat(upload(file(PDF_BYTES))).hasStatusOk().bodyJson().isStrictlyEqualTo(STORED_JSON);
        }

        @Test
        void post_replacement_passesVersion() {
            given(cvs.upload(any(), eq(2L))).willReturn(STORED);

            assertThat(mvc.post()
                            .uri("/api/cv")
                            .multipart()
                            .file(file(PDF_BYTES))
                            .param("version", "2"))
                    .hasStatusOk();
        }

        @Test
        void post_largerThanFiveMegabytes_isRefusedUnread() {
            MockMultipartFile large = file(new byte[(int) CvUpload.MAX_BYTES + 1]);

            ProblemAssert.assertThat(upload(large)).isProblem(HttpStatus.BAD_REQUEST, TOO_LARGE);
            verify(cvs, never()).upload(any(), any());
        }

        @Test
        void post_unsupportedFormat_isRefused() {
            given(cvs.upload(any(), isNull()))
                    .willThrow(new InvalidValueException(CvRefusal.FORMAT_UNSUPPORTED.with()));

            ProblemAssert.assertThat(upload(file(PDF_BYTES)))
                    .isProblem(
                            HttpStatus.BAD_REQUEST,
                            "The server reads a CV in PDF or .docx only: save it as PDF or .docx");
        }

        @Test
        void post_staleVersion_returnsConflict() {
            given(cvs.upload(any(), isNull())).willThrow(new ConcurrentUpdateException(CvRefusal.CHANGED.with()));

            ProblemAssert.assertThat(upload(file(PDF_BYTES))).isProblem(HttpStatus.CONFLICT, CHANGED);
        }

        private MvcTestResult upload(MockMultipartFile file) {
            return mvc.post().uri("/api/cv").multipart().file(file).exchange();
        }

        private static MockMultipartFile file(byte[] bytes) {
            return new MockMultipartFile("file", "alex-example-cv.pdf", "application/pdf", bytes);
        }
    }

    @Nested
    class Delete {

        @Test
        void delete_readVersion_returnsNoContent() {
            assertThat(mvc.delete().uri("/api/cv").param("version", "3")).hasStatus(HttpStatus.NO_CONTENT);
            verify(cvs).delete(3L);
        }

        @Test
        void delete_staleVersion_returnsConflict() {
            willThrow(new ConcurrentUpdateException(CvRefusal.CHANGED.with()))
                    .given(cvs)
                    .delete(2L);

            ProblemAssert.assertThat(mvc.delete().uri("/api/cv").param("version", "2"))
                    .isProblem(HttpStatus.CONFLICT, CHANGED);
        }

        @Test
        void delete_none_returnsNotFound() {
            willThrow(new CvMissingException()).given(cvs).delete(3L);

            ProblemAssert.assertThat(mvc.delete().uri("/api/cv").param("version", "3"))
                    .isProblem(HttpStatus.NOT_FOUND, MISSING);
        }
    }

    @Nested
    class Read {

        @Test
        void text_stored_returnsTextAndPages() {
            given(cvs.require()).willReturn(STORED);

            assertThat(mvc.get().uri("/api/cv/text")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                            {"text": "Alex Example Java engineer", "pages": 2, "pagesWithoutText": [2]}""");
        }

        @Test
        void text_none_returnsNotFound() {
            given(cvs.require()).willThrow(new CvMissingException());

            ProblemAssert.assertThat(mvc.get().uri("/api/cv/text")).isProblem(HttpStatus.NOT_FOUND, MISSING);
        }

        @Test
        void file_pdf_isShownInlineWithoutSniffing() {
            given(cvs.file()).willReturn(new CvFile("Alex Example CV (1).pdf", CvFormat.PDF, PDF_BYTES));

            assertThat(mvc.get().uri("/api/cv/file"))
                    .hasStatusOk()
                    .hasContentType("application/pdf")
                    .hasHeader("X-Content-Type-Options", "nosniff")
                    .hasHeader("Content-Disposition", "inline; filename=\"Alex_Example_CV__1_.pdf\"")
                    .hasBodyTextEqualTo("%PDF-1.7 made-up");
        }

        @Test
        void file_docx_isDownloaded() {
            given(cvs.file()).willReturn(new CvFile("cv.docx", CvFormat.DOCX, PDF_BYTES));

            assertThat(mvc.get().uri("/api/cv/file"))
                    .hasStatusOk()
                    .hasContentType(CvController.DOCX)
                    .hasHeader("Content-Disposition", "attachment; filename=\"cv.docx\"");
        }

        @Test
        void file_none_returnsNotFound() {
            given(cvs.file()).willThrow(new CvMissingException());

            ProblemAssert.assertThat(mvc.get().uri("/api/cv/file")).isProblem(HttpStatus.NOT_FOUND, MISSING);
        }
    }
}
