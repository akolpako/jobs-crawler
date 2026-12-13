package io.github.akolpako.jobscrawler.application.cv;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CvGuidesTest {

    private static final String TOOL_OF_AGENT_OR_MODEL = "(?s).*\\b(submit_cv_[a-z]+|cv_[a-z_]+)\\b.*";

    private final CvGuides guides = new CvGuides();

    @Test
    void review_readByAgentAndModel_namesNoTool() {
        String guide = guides.review();

        assertThat(guide).doesNotMatch(TOOL_OF_AGENT_OR_MODEL);
    }

    @Test
    void fit_recommendations_askForAFirstSentenceThatReadsOnItsOwn() {
        String guide = guides.fit();

        assertThat(guide).contains("Make that first sentence a whole piece of advice that reads on its own");
    }

    @Test
    void fit_readByAgentAndModel_namesNoTool() {
        String guide = guides.fit();

        assertThat(guide).doesNotMatch(TOOL_OF_AGENT_OR_MODEL);
    }
}
