package io.github.akolpako.jobscrawler.application.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.fake.FakeSchemaStore;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class FullExportServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final int DATABASE_SCHEMA = 8;

    private final DatabaseArchiveWriter writer = mock(DatabaseArchiveWriter.class);
    private final ArchiveSink sink = mock(ArchiveSink.class);
    private final FullExportService service =
            new FullExportService(new FakeSchemaStore(DATABASE_SCHEMA), writer, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void exportFull_anyDatabase_writesItWithSchemaVersionAndTimeToSink() {
        service.exportFull(sink);

        verify(writer).write(8, NOW, sink);
    }
}
