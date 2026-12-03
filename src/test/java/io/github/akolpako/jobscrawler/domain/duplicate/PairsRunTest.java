package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

class PairsRunTest {

    private static final String EXPORT = "dedup.pairs";
    private static final String RESULTS = "dedup.out";

    private static Path sample() throws URISyntaxException {
        return Path.of(Objects.requireNonNull(PairsRunTest.class.getResource("/dedup/sample-pairs.json"))
                .toURI());
    }

    @Test
    void run_sample_givesVerdictsOfBothRules() throws URISyntaxException {
        List<PairsRun.Result> results = PairsRun.run(sample());

        assertThat(results)
                .extracting(
                        PairsRun.Result::vacancyId,
                        PairsRun.Result::verdict,
                        PairsRun.Result::rule,
                        PairsRun.Result::keyAndJaccard)
                .containsExactly(
                        tuple("linkedin-1", "merged", "strong_text", "merged"),
                        tuple("linkedin-2", "doubtful", "similar_text", "none"),
                        tuple("jobsch-3", "parallel", "parallel_veto", "none"));
    }

    @Test
    void run_sample_givesSignals() throws URISyntaxException {
        List<PairsRun.Result> results = PairsRun.run(sample());

        assertThat(results.get(1).signals())
                .isEqualTo(new PairsRun.Signals(
                        1, 118.0 / 298, 118.0 / 298, List.of(120, 300), "same", false, "different", "none"));
    }

    @Test
    @EnabledIfSystemProperty(named = EXPORT, matches = ".+")
    void run_export_writesResults() {
        Path export = Path.of(System.getProperty(EXPORT));
        Path out = Path.of(System.getProperty(RESULTS, "target/dedup-results.json"));

        PairsRun.write(PairsRun.run(export), out);

        assertThat(out).isNotEmptyFile();
    }
}
