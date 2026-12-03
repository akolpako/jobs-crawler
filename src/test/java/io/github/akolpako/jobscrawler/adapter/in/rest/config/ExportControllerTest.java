package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.fake.FixedCalendar;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigExport;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportConfigUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportFullUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.SequencedMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(ExportController.class)
@Import(ExportControllerTest.NewYorkCalendar.class)
class ExportControllerTest {

    private static final Instant HALF_PAST_MIDNIGHT_20_NOV_ZURICH = Instant.parse("2026-11-19T23:30:00Z");
    private static final ConfigExport EXPORT = new ConfigExport(HALF_PAST_MIDNIGHT_20_NOV_ZURICH, files());

    @TestConfiguration
    static class NewYorkCalendar {

        @Bean
        PipelineCalendar calendar() {
            return new FixedCalendar(HALF_PAST_MIDNIGHT_20_NOV_ZURICH, ZoneId.of("America/New_York"));
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ExportConfigUseCase exportConfig;

    @MockitoBean
    private ExportFullUseCase exportFull;

    @Test
    void export_config_returnsZipOfFiles() throws IOException {
        given(exportConfig.exportConfig()).willReturn(EXPORT);

        MvcTestResult result = mvc.get().uri("/api/export?scope=config").exchange();

        assertThat(ZipFiles.unzip(result.getResponse().getContentAsByteArray())).isEqualTo(files());
    }

    @Test
    void export_config_namesAttachmentByDayInZoneOfPipeline() {
        given(exportConfig.exportConfig()).willReturn(EXPORT);

        assertThat(mvc.get().uri("/api/export?scope=config"))
                .hasStatusOk()
                .hasContentType("application/zip")
                .hasHeader("Content-Disposition", "attachment; filename=\"jobs-config-2026-11-19.zip\"");
    }

    @Test
    void export_full_returnsZipOfFilesWithLines() throws IOException {
        willAnswer(writesManifestAndEmptyRuns()).given(exportFull).exportFull(any());

        MvcTestResult result = mvc.get().uri("/api/export?scope=full").exchange();

        assertThat(ZipFiles.unzip(result.getResponse().getContentAsByteArray()))
                .containsExactly(
                        entry("vacancies.jsonl", "{\"_id\": \"vacancy-1\"}\n{\"_id\": \"vacancy-2\"}\n"),
                        entry("manifest.json", "{\"scope\": \"full\"}\n"));
    }

    @Test
    void export_full_namesAttachmentByDayInZoneOfPipeline() {
        assertThat(mvc.get().uri("/api/export?scope=full"))
                .hasStatusOk()
                .hasContentType("application/zip")
                .hasHeader("Content-Disposition", "attachment; filename=\"jobs-full-2026-11-19.zip\"");
    }

    @Test
    void export_unknownScope_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/export?scope=everything"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown scope 'everything': only 'config' and 'full' are exported");
    }

    @Test
    void export_noSettings_returnsConflict() {
        given(exportConfig.exportConfig()).willThrow(new SettingsNotConfiguredException());

        ProblemAssert.assertThat(mvc.get().uri("/api/export?scope=config"))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Settings are not configured: load a preset or import a config archive first");
    }

    private static Answer<Void> writesManifestAndEmptyRuns() {
        return invocation -> {
            ArchiveSink sink = invocation.getArgument(0);
            sink.file("vacancies.jsonl", Stream.of("{\"_id\": \"vacancy-1\"}", "{\"_id\": \"vacancy-2\"}"));
            sink.file("runs.jsonl", Stream.of());
            sink.file("manifest.json", Stream.of("{\"scope\": \"full\"}"));
            return null;
        };
    }

    private static SequencedMap<String, String> files() {
        SequencedMap<String, String> files = new LinkedHashMap<>();
        files.put("manifest.json", "{\"scope\": \"config\"}\n");
        files.put("settings.jsonl", "{\"_id\": \"settings\"}\n");
        return files;
    }
}
