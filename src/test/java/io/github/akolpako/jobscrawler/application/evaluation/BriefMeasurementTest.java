package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderCapabilities;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class BriefMeasurementTest {

    private static final String COMPANY = "--company=Example Systems AG";

    @TempDir
    Path directory;

    private final ScriptedBrief provider = new ScriptedBrief();

    @Test
    void report_openAiModel_printsTheBriefItsSourcesAndTheCost() throws IOException {
        List<String> report = report(keyFile(), COMPANY, "--provider=openai", "--model=gpt-6.1-terra");

        assertThat(report)
                .containsSubsequence(
                        "Model gpt-6.1-terra",
                        "Builds example software.",
                        "Sources: 1",
                        "  https://example.com/about",
                        "Tokens: input 10000, output 1000, cache write 0, cache read 0; web searches 2",
                        "Cost: $0.0350, limit $0.50");
        assertThat(provider.requests)
                .singleElement()
                .extracting(ProviderRequest::model)
                .isEqualTo("gpt-6.1-terra");
    }

    @Test
    void report_noCompany_asksNoModel() throws IOException {
        assertThat(report(keyFile())).containsExactly(BriefMeasurement.USAGE);
        assertThat(provider.requests).isEmpty();
    }

    @Test
    void report_noKeyFile_asksNoModel() {
        assertThat(report(COMPANY)).containsExactly(Measurement.SKIPPED);
        assertThat(provider.requests).isEmpty();
    }

    @Test
    void report_providerWithoutAnswer_namesTheFailureAlone() throws IOException {
        provider.down = true;

        assertThat(report(keyFile(), COMPANY, "--provider=openai", "--model=gpt-6.1-terra"))
                .contains(
                        "No answer: UNAVAILABLE",
                        "Calls answered: 0, failed: 1, not made since the limit was spent: 0");
    }

    private List<String> report(String... arguments) {
        return BriefMeasurement.report(List.of(arguments), (_, purse) -> new MeasuredModel(provider, purse));
    }

    private String keyFile() throws IOException {
        return Files.writeString(directory.resolve("key"), "made-up-key-of-a-test-0000\n")
                .toString();
    }

    private static final class ScriptedBrief implements ProviderClient {

        private final List<ProviderRequest> requests = new ArrayList<>();
        private boolean down;

        @Override
        public ProviderKind provider() {
            return ProviderKind.OPENAI;
        }

        @Override
        public ProviderCapabilities capabilities() {
            return new ProviderCapabilities(true, true, 30_000);
        }

        @Override
        public List<OfferedModel> models(ProviderAccess access) {
            return List.of();
        }

        @Override
        public List<OfferedModel> modelsQuickly(ProviderAccess access) {
            return List.of();
        }

        @Override
        public ProviderReply send(ProviderAccess access, ProviderRequest request) {
            requests.add(request);
            if (down) {
                throw new ProviderException(ProviderFailure.UNAVAILABLE, "made-up answer of a provider");
            }
            return new ProviderReply(
                    JsonMapper.builder().build().readTree("{\"text\": \"Builds example software.\"}"),
                    "",
                    "completed",
                    new TokenUsage(10_000, 1_000, 0, 0, 2),
                    "{}",
                    List.of(new Company.WebPage("https://example.com/about", "About")),
                    List.of());
        }
    }
}
