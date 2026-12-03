package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Test;

class DuplicateWordsTest {

    @Test
    void new_entries_areStripped() {
        DuplicateWords words = new DuplicateWords(List.of(" senior "), List.of(" Job ID"));

        assertThat(words).isEqualTo(new DuplicateWords(List.of("senior"), List.of("Job ID")));
    }

    @Test
    void new_blankEntry_isRefused() {
        assertThatThrownBy(() -> new DuplicateWords(List.of("senior", " "), List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("dedupLevelWords must not have blank entries");
    }

    @Test
    void new_repeatedEntryInAnotherCase_isRefused() {
        assertThatThrownBy(() -> new DuplicateWords(List.of(), List.of("Job ID", "job id")))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("dedupReferenceLabels must not repeat an entry");
    }

    @Test
    void new_levelOfTwoWords_isRefused() {
        assertThatThrownBy(() -> new DuplicateWords(List.of("team lead"), List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("dedupLevelWords must be single words");
    }
}
