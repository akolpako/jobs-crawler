package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

class DuplicateRegressionTest {

    private static final String PAIRS = "dedup.pairs";
    private static final String OK = "ok";

    static Stream<Arguments> pairs() {
        Path file = Path.of(System.getProperty(PAIRS, ""));
        LabelledSet set = JsonMapper.builder().build().readValue(file.toFile(), LabelledSet.class);
        List<PairsRun.Result> results = PairsRun.run(set.export());
        return IntStream.range(0, set.pairs().size()).mapToObj(index -> {
            LabelledPair pair = set.pairs().get(index);
            PairsRun.Result result = results.get(index);
            return Arguments.of(pair.vacancy() + ":" + pair.candidate(), pair, result.verdict());
        });
    }

    @EnabledIfSystemProperty(named = PAIRS, matches = ".+")
    @ParameterizedTest(name = "{0}")
    @MethodSource("pairs")
    void decide_labelledPair_givesTheAnswerOrItsKnownError(String key, LabelledPair pair, String verdict) {
        String outcome = outcome(verdict, pair.answer());

        assertThat(outcome)
                .as("%s: the rules say %s, the label %s", key, verdict, pair.answer())
                .isEqualTo(Objects.requireNonNullElse(pair.known(), OK));
    }

    private static String outcome(String verdict, String answer) {
        boolean merged = verdict.equals("merged") || verdict.equals("merged_hidden");
        boolean linked = verdict.equals("parallel") || verdict.equals("reposted");
        if (answer.equals("unsure")) {
            return merged ? "false_merge" : OK;
        }
        if (merged) {
            return answer.equals("same") ? OK : "false_merge";
        }
        if (linked) {
            return answer.equals("different") ? "false_link" : OK;
        }
        if (verdict.equals("doubtful")) {
            return switch (answer) {
                case "same" -> "missed_merge";
                case "different" -> "false_link";
                default -> OK;
            };
        }
        return switch (answer) {
            case "same" -> "missed";
            case "sibling" -> "missed_link";
            default -> OK;
        };
    }

    private record LabelledSet(
            double threshold,
            List<PairsRun.ExportedPlace> places,
            List<LabelledVacancy> vacancies,
            List<LabelledPair> pairs) {

        PairsRun.Export export() {
            Map<String, PairsRun.Side> sides =
                    vacancies.stream().collect(Collectors.toMap(LabelledVacancy::id, LabelledVacancy::side));
            Function<String, PairsRun.Side> side = id -> Objects.requireNonNull(sides.get(id), id);
            return new PairsRun.Export(
                    threshold,
                    places,
                    pairs.stream()
                            .map(pair -> new PairsRun.Pair(
                                    side.apply(pair.vacancy()),
                                    side.apply(pair.candidate()),
                                    pair.candidateSeen(),
                                    pair.candidateStatus()))
                            .toList());
        }
    }

    private record LabelledVacancy(
            String id,
            String site,
            String role,
            String text,
            @Nullable String city,
            PairsRun.@Nullable Spelling spelling,
            @Nullable String company,
            @Nullable String posted) {

        PairsRun.Side side() {
            return new PairsRun.Side(id, site, role, text, city, spelling);
        }
    }

    private record LabelledPair(
            String vacancy,
            String candidate,
            boolean candidateSeen,
            String candidateStatus,
            String answer,
            String by,
            @Nullable String known) {}
}
