package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ComparedTextTest {

    @Test
    void of_adapterLines_areSkippedWithTheirSpans() {
        ComparedText text = ComparedText.of("Java team\nExperience level: Senior\nexperience matters");

        assertThat(text.words()).extracting(Word::key).containsExactly("java", "team", "experience", "matters");
        assertThat(text.skipped())
                .containsExactly(new Word("experience", 10, 20), new Word("level", 21, 26), new Word("senior", 28, 34));
    }

    @Test
    void of_labelInsideAnEmployerSentence_isCompared() {
        ComparedText text = ComparedText.of("Your employment type: full-time");

        assertThat(text.skipped()).isEmpty();
    }
}
