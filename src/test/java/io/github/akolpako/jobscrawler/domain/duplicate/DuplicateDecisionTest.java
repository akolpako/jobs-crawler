package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DuplicateDecisionTest {

    @ParameterizedTest
    @CsvSource({"MERGED, MERGED", "NOT_DUPLICATE, NOT_DUPLICATE", "SPLIT, SPLIT"})
    void verdict_userCall_isTheUsersVerdict(UserVerdict verdict, JournalVerdict expected) {
        DuplicateDecision decision = DuplicateDecisionFixture.byUser(verdict).build();

        assertThat(decision.verdict()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"MERGED, MERGED", "MERGED_HIDDEN, MERGED_HIDDEN", "DOUBTFUL, DOUBTFUL", "NONE, NONE"})
    void verdict_checked_isTheVerdictOfTheRules(PairVerdict verdict, JournalVerdict expected) {
        DuplicateDecision decision = DuplicateDecisionFixture.checked()
                .withVerdict(verdict, PairRule.STRONG_TEXT)
                .build();

        assertThat(decision.verdict()).isEqualTo(expected);
    }

    @Test
    void pairKey_eitherOrder_isTheSame() {
        DuplicateDecision decision = DuplicateDecisionFixture.checked()
                .withPair("vacancy-2", "vacancy-1")
                .build();

        assertThat(decision.pairKey()).isEqualTo("vacancy-1:vacancy-2");
    }
}
