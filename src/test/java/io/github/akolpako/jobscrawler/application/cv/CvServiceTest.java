package io.github.akolpako.jobscrawler.application.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.application.fake.FakeCvFileStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvReader;
import io.github.akolpako.jobscrawler.application.fake.FakeCvRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingCvRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvUpload;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CvServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T09:00:00Z");
    private static final CvUpload FIRST = upload("Alex Example, first CV");
    private static final CvUpload SECOND = upload("Alex Example, second CV");
    private static final String OTHER_INSTANCE_CV_ID = "cv-of-other-instance";

    private final FakeCvRepository records = new FakeCvRepository();
    private final FakeCvFileStore files = new FakeCvFileStore();
    private final FakeCvFitRepository fits = new FakeCvFitRepository();
    private final AdviseCvUseCase advice = mock(AdviseCvUseCase.class);
    private final MutableClock clock = new MutableClock(NOW);
    private final CvService service = serviceOn(records);

    private CvService serviceOn(CvRepository stored) {
        return new CvService(new CvStorage(stored, files, fits), new FakeCvReader(), advice, clock);
    }

    private static CvUpload upload(String text) {
        return new CvUpload("alex-example-cv.pdf", text.getBytes(StandardCharsets.UTF_8));
    }

    @Nested
    class Upload {

        @Test
        void upload_first_storesRecordPointingToItsFile() {
            Cv stored = service.upload(FIRST, null);

            assertThat(records.find()).contains(stored);
            assertThat(files.find(stored.cvId())).hasValue(FIRST.bytes());
        }

        @Test
        void upload_sameFileAgain_returnsStoredUnchanged() {
            Cv first = service.upload(FIRST, null);

            Cv again = service.upload(FIRST, null);

            assertThat(again).isEqualTo(first);
            assertThat(files.ids()).containsExactly(first.cvId());
        }

        @Test
        void upload_newFile_startsGeneralRecommendations() {
            service.upload(FIRST, null);

            verify(advice).startAfterUpload();
        }

        @Test
        void upload_sameFileAgain_startsNothing() {
            service.upload(FIRST, null);
            clearInvocations(advice);

            service.upload(FIRST, null);

            verifyNoInteractions(advice);
        }

        @Test
        void upload_replacing_deletesRecommendationsOnReplacedCv() {
            Cv first = service.upload(FIRST, null);
            fits.save(CvFitAdviceFixture.create().withCvId(first.cvId()).build());

            service.upload(SECOND, first.version());

            assertThat(fits.find("vacancy-1")).isEmpty();
        }

        @Test
        void upload_staleVersion_refusesAndDeletesOwnFile() {
            Cv first = service.upload(FIRST, null);

            assertThatThrownBy(() -> service.upload(SECOND, 7L)).isInstanceOf(ConcurrentUpdateException.class);
            assertThat(files.ids()).containsExactly(first.cvId());
        }

        @Test
        void upload_unsupportedFormat_writesNothing() {
            CvUpload rtf = upload(FakeCvReader.UNSUPPORTED + " made-up");

            assertThatThrownBy(() -> service.upload(rtf, null)).isInstanceOf(InvalidValueException.class);
            assertThat(records.find()).isEmpty();
            assertThat(files.ids()).isEmpty();
        }
    }

    @Nested
    class AnotherInstanceWritesBetweenSaveAndCleanup {

        private final CvService raced = serviceOn(new OtherInstanceSavesAfter(records, files));

        @Test
        void upload_replacing_keepsFileTheRecordPointsTo() {
            service.upload(FIRST, null);

            raced.upload(SECOND, 0L);

            assertThat(records.find()).get().extracting(Cv::cvId).isEqualTo(OTHER_INSTANCE_CV_ID);
            assertThat(files.find(OTHER_INSTANCE_CV_ID)).isPresent();
        }
    }

    @Nested
    class NoCv {

        @Test
        void require_none_throwsMissing() {
            assertThatThrownBy(service::require).isInstanceOf(CvMissingException.class);
        }

        @Test
        void file_none_throwsMissing() {
            assertThatThrownBy(service::file).isInstanceOf(CvMissingException.class);
        }

        @Test
        void delete_none_throwsMissing() {
            assertThatThrownBy(() -> service.delete(0L)).isInstanceOf(CvMissingException.class);
        }
    }

    @Test
    void delete_stored_deletesRecommendationsForVacancies() {
        Cv stored = service.upload(FIRST, null);
        fits.save(CvFitAdviceFixture.create().withCvId(stored.cvId()).build());

        service.delete(0L);

        assertThat(fits.find("vacancy-1")).isEmpty();
    }

    @Test
    void delete_staleVersion_keepsRecordAndFile() {
        Cv stored = service.upload(FIRST, null);

        assertThatThrownBy(() -> service.delete(3L)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(files.ids()).containsExactly(stored.cvId());
    }

    @Test
    void file_stored_returnsBytesNameAndFormat() {
        service.upload(FIRST, null);

        assertThat(service.file())
                .satisfies(file -> assertThat(file.bytes()).isEqualTo(FIRST.bytes()))
                .satisfies(file -> assertThat(file.fileName()).isEqualTo("alex-example-cv.pdf"));
    }

    private static final class OtherInstanceSavesAfter extends ForwardingCvRepository {

        private final CvFileStore files;

        OtherInstanceSavesAfter(CvRepository delegate, CvFileStore files) {
            super(delegate);
            this.files = files;
        }

        @Override
        public Cv save(Cv cv) {
            Cv saved = super.save(cv);
            files.insert(OTHER_INSTANCE_CV_ID, "other upload".getBytes(StandardCharsets.UTF_8), NOW);
            super.save(CvFixture.create()
                    .withCvId(OTHER_INSTANCE_CV_ID)
                    .withVersion(saved.version())
                    .build());
            return saved;
        }
    }
}
