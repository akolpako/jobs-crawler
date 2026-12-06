package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.cv.CvService;
import io.github.akolpako.jobscrawler.application.cv.CvStorage;
import io.github.akolpako.jobscrawler.application.fake.FakeCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvReader;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvUpload;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoCvRepository.class, MongoCvFileStore.class})
class MongoCvReplacementTest {

    private static final Instant NOW = Instant.parse("2026-12-01T09:00:00Z");
    private static final CvUpload FIRST = upload("Alex Example, first CV");
    private static final CvUpload SECOND = upload("Alex Example, second CV");
    private static final byte[] FOREIGN_BYTES = "another upload".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MongoCvRepository records;

    @Autowired
    private MongoCvFileStore files;

    @Autowired
    private MongoOperations mongo;

    private final MutableClock clock = new MutableClock(NOW);
    private CvService service;

    @BeforeEach
    void assemble() {
        service = new CvService(
                new CvStorage(records, files, new FakeCvFitRepository()),
                new FakeCvReader(),
                mock(AdviseCvUseCase.class),
                clock);
    }

    @Test
    void upload_staleVersion_deletesOwnFile() {
        Cv first = service.upload(FIRST, null);

        assertThatThrownBy(() -> service.upload(SECOND, null)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(fileIds()).containsExactly(first.cvId());
    }

    @Test
    void upload_replacing_deletesOnlyFileOfReadCv() {
        service.upload(FIRST, null);
        files.insert("foreign", FOREIGN_BYTES, NOW);

        Cv second = service.upload(SECOND, 0L);

        assertThat(fileIds()).containsExactlyInAnyOrder(second.cvId(), "foreign");
    }

    @Test
    void upload_orphans_deletesOlderThanQuarterHourOnly() {
        files.insert("old-orphan", FOREIGN_BYTES, NOW.minus(Duration.ofMinutes(16)));
        files.insert("fresh-foreign", FOREIGN_BYTES, NOW.minus(Duration.ofMinutes(1)));

        Cv first = service.upload(FIRST, null);

        assertThat(fileIds()).containsExactlyInAnyOrder(first.cvId(), "fresh-foreign");
    }

    @Test
    void upload_sameFileAgain_writesNothing() {
        Cv first = service.upload(FIRST, null);

        Cv again = service.upload(FIRST, 0L);

        assertThat(again).isEqualTo(first);
        assertThat(fileIds()).containsExactly(first.cvId());
    }

    @Test
    void delete_readVersion_deletesRecordAndFile() {
        service.upload(FIRST, null);

        service.delete(0L);

        assertThat(records.find()).isEmpty();
        assertThat(fileIds()).isEmpty();
    }

    private List<String> fileIds() {
        return mongo.getCollection(MongoCvFileStore.COLLECTION)
                .distinct("_id", String.class)
                .into(new ArrayList<>());
    }

    private static CvUpload upload(String text) {
        return new CvUpload("alex-example-cv.pdf", text.getBytes(StandardCharsets.UTF_8));
    }
}
