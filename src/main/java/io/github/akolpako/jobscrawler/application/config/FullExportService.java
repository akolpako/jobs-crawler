package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportFullUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveWriter;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import java.time.Clock;

public class FullExportService implements ExportFullUseCase {

    private final SchemaStore schema;
    private final DatabaseArchiveWriter writer;
    private final Clock clock;

    public FullExportService(SchemaStore schema, DatabaseArchiveWriter writer, Clock clock) {
        this.schema = schema;
        this.writer = writer;
        this.clock = clock;
    }

    @Override
    public void exportFull(ArchiveSink sink) {
        writer.write(schema.version(), clock.instant(), sink);
    }
}
