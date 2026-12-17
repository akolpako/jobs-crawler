package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class CardVerdictTest {

    @Test
    void reject_withoutRules_isRefused() {
        assertThatThrownBy(() -> new CardVerdict(CardVerdict.Answer.REJECT, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void later_withRules_isRefused() {
        List<RuleBreach> rules = List.of(new RuleBreach("role", "Frontend Developer"));

        assertThatThrownBy(() -> new CardVerdict(CardVerdict.Answer.LATER, rules))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
