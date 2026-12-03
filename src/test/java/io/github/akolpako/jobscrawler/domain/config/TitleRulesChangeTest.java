package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TitleRulesChangeTest {

    private static final TitleRules SAVED = new TitleRules(List.of("java"), List.of("junior"), List.of());
    private static final List<StoredTitle> TITLES = List.of(
            new StoredTitle("v1", "Junior Java Developer", TitleOutcome.UNRATED),
            new StoredTitle("v2", "Java Developer", TitleOutcome.GREEN),
            new StoredTitle("v3", "Java Architect", TitleOutcome.RED),
            new StoredTitle("v4", "Kotlin Developer", TitleOutcome.UNRATED));

    @Test
    void between_changedRules_countsTitlesThatChangeSides() {
        TitleRules changed = new TitleRules(List.of("java", "kotlin"), List.of("architect"), List.of());

        TitleRulesChange change = TitleRulesChange.between(SAVED, changed, TITLES);

        assertThat(change).isEqualTo(new TitleRulesChange(2, 1));
    }

    @Test
    void between_sameRules_changesNothing() {
        TitleRulesChange change = TitleRulesChange.between(SAVED, SAVED, TITLES);

        assertThat(change).isEqualTo(new TitleRulesChange(0, 0));
    }
}
