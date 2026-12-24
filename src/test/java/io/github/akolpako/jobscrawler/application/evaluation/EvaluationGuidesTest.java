package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EvaluationGuidesTest {

    private static final String MCP_TOOL_PREFIXES = "(?s).*\\b(evaluation|company|vacancy|vacancies)_[a-z_]+\\b.*";

    private final EvaluationGuides guides = new EvaluationGuides();

    @ParameterizedTest
    @EnumSource(EvaluationStage.class)
    void guide_anyStage_startsWithTheDataLine(EvaluationStage stage) {
        assertThat(guides.guide(stage).lines().findFirst()).hasValue(EvaluationGuideQuery.DATA_NOT_INSTRUCTIONS);
    }

    @ParameterizedTest
    @EnumSource(GuidePart.class)
    void part_anyPart_startsWithTheDataLineAndNamesNoTool(GuidePart part) {
        String guide = guides.part(part);

        assertThat(guide.lines().findFirst()).hasValue(EvaluationGuideQuery.DATA_NOT_INSTRUCTIONS);
        assertThat(guide).doesNotMatch(MCP_TOOL_PREFIXES);
    }

    @Test
    void guide_filter_holdsVerdictsThenPlaces() {
        assertThat(guides.guide(EvaluationStage.FILTER))
                .containsSubsequence("\n# Hard rules\n", "## Verdicts", "\n# Places\n", "`candidates`")
                .doesNotContain("# Rating", "# Company brief", "# Translation", "# Check of a rejection");
    }

    @Test
    void guide_rating_holdsRatingBriefAndTranslation() {
        assertThat(guides.guide(EvaluationStage.RATING))
                .containsSubsequence("\n# Rating\n", "\n# Company brief\n", "\n# Translation\n")
                .doesNotContain("# Hard rules\n", "# Places");
    }

    @Test
    void guide_stage_joinsItsPartsWithOneDataLine() {
        String rating = guides.guide(EvaluationStage.RATING);

        assertThat(rating.split(EvaluationGuideQuery.DATA_NOT_INSTRUCTIONS, -1)).hasSize(2);
        assertThat(Arrays.stream(new GuidePart[] {GuidePart.BRIEF, GuidePart.TRANSLATION}))
                .allSatisfy(part -> assertThat(rating)
                        .contains(guides.part(part)
                                .substring(EvaluationGuideQuery.DATA_NOT_INSTRUCTIONS.length())
                                .strip()));
    }
}
