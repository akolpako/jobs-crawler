package io.github.akolpako.jobscrawler.domain.proposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOutcome.InPlace;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOutcome.Outdated;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RuleChangeTest {

    private static final Criteria CRITERIA = CriteriaFixture.create().build();
    private static final TitleRules TITLE_RULES =
            SettingsFixture.create().build().titleRules();
    private static final HardRule OFFICE = new HardRule("office", "Office", null, "Office days not stated", null);
    private static final RuleValue.HardRuleValue OFFICE_VALUE = RuleValue.HardRuleValue.of(OFFICE);
    private static final RuleChange JUNIOR_PREFIX = RuleChange.of(
            RuleTarget.TITLE_FAIL,
            ChangeOp.UPDATE,
            "junior",
            new RuleValue.TitleWord("junior"),
            new RuleValue.TitleWord("junior*"));

    private static <T> T changed(ChangeOutcome<T> outcome) {
        assertThat(outcome).isInstanceOf(ChangeOutcome.Changed.class);
        return ((ChangeOutcome.Changed<T>) outcome).rules();
    }

    @Nested
    class Criteria_ {

        @Test
        void applyTo_addHardRule_appendsItWithKeyOfLabel() {
            Criteria changed = changed(RuleProposalFixture.ADD_CLEARANCE.applyTo(CRITERIA));

            assertThat(changed.hardRules())
                    .last()
                    .isEqualTo(new HardRule(
                            "security_clearance",
                            "Security clearance",
                            "Swiss security clearance required",
                            null,
                            null));
        }

        @Test
        void applyTo_addHardRuleThatIsThere_isInPlace() {
            Criteria withClearance = changed(RuleProposalFixture.ADD_CLEARANCE.applyTo(CRITERIA));

            assertThat(RuleProposalFixture.ADD_CLEARANCE.applyTo(withClearance)).isInstanceOf(InPlace.class);
        }

        @Test
        void applyTo_addMinus_takesNextNumber() {
            RuleChange addMinus = RuleChange.of(
                    RuleTarget.MINUS,
                    ChangeOp.ADD,
                    null,
                    null,
                    new RuleValue.ScoredRuleValue(null, "On-call duty", -1, "On call"));

            Criteria changed = changed(addMinus.applyTo(CRITERIA));

            assertThat(changed.minus()).last().isEqualTo(new Rule(6, "On-call duty", -1, "On call"));
        }

        @Test
        void applyTo_updateMinus_replacesItInPlace() {
            Criteria changed = changed(RuleProposalFixture.HEAVIER_CONSULTING.applyTo(CRITERIA));

            assertThat(changed.minus()).element(1).isEqualTo(new Rule(2, "Consulting or body leasing", -5));
        }

        @Test
        void applyTo_updateOfRuleChangedSince_isOutdated() {
            Criteria changedSince = CriteriaFixture.create()
                    .withMinus(new Rule(1, "Low ceiling", -2), new Rule(2, "Consulting", -3))
                    .build();

            assertThat(RuleProposalFixture.HEAVIER_CONSULTING.applyTo(changedSince))
                    .isInstanceOf(Outdated.class);
        }

        @Test
        void applyTo_updateDoneSince_isInPlace() {
            Criteria heavier = changed(RuleProposalFixture.HEAVIER_CONSULTING.applyTo(CRITERIA));

            assertThat(RuleProposalFixture.HEAVIER_CONSULTING.applyTo(heavier)).isInstanceOf(InPlace.class);
        }

        @Test
        void applyTo_removeHardRule_dropsIt() {
            RuleChange remove = RuleChange.of(RuleTarget.HARD_RULE, ChangeOp.REMOVE, "office", OFFICE_VALUE, null);

            Criteria changed = changed(remove.applyTo(CRITERIA));

            assertThat(changed.hardRules())
                    .extracting(HardRule::key)
                    .containsExactly("role", "level", "language", "client");
        }

        @Test
        void applyTo_removeOfRuleGone_isInPlace() {
            RuleChange remove = RuleChange.of(RuleTarget.HARD_RULE, ChangeOp.REMOVE, "office", OFFICE_VALUE, null);
            Criteria withoutOffice = changed(remove.applyTo(CRITERIA));

            assertThat(remove.applyTo(withoutOffice)).isInstanceOf(InPlace.class);
        }

        @Test
        void applyTo_removeOfRuleChangedSince_isOutdated() {
            RuleChange remove = RuleChange.of(RuleTarget.HARD_RULE, ChangeOp.REMOVE, "office", OFFICE_VALUE, null);
            Criteria officeChanged = CriteriaFixture.create()
                    .withHardRules(new HardRule("office", "Office", "Five office days", null, null))
                    .build();

            assertThat(remove.applyTo(officeChanged)).isInstanceOf(Outdated.class);
        }

        @Test
        void applyTo_updateHardRule_keepsItsKey() {
            RuleChange update = RuleChange.of(
                    RuleTarget.HARD_RULE,
                    ChangeOp.UPDATE,
                    "office",
                    OFFICE_VALUE,
                    new RuleValue.HardRuleValue(null, "Office", "Five office days", "Office days not stated", null));

            Criteria changed = changed(update.applyTo(CRITERIA));

            assertThat(changed.hardRule("office"))
                    .contains(new HardRule("office", "Office", "Five office days", "Office days not stated", null));
        }

        @Test
        void applyTo_titleChange_isRefused() {
            assertThatThrownBy(() -> RuleProposalFixture.DROP_ENTWICKLER.applyTo(CRITERIA))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class TitleRules_ {

        @Test
        void applyTo_removePassWord_dropsIt() {
            TitleRules changed = changed(RuleProposalFixture.DROP_ENTWICKLER.applyTo(TITLE_RULES));

            assertThat(changed).isEqualTo(new TitleRules(List.of("java"), List.of("junior"), List.of("java")));
        }

        @Test
        void applyTo_addOverride_appendsIt() {
            TitleRules changed = changed(RuleProposalFixture.OVERRIDE_KOTLIN.applyTo(TITLE_RULES));

            assertThat(changed.overrides()).containsExactly("java", "kotlin");
        }

        @Test
        void applyTo_addWordThereInOtherCase_isInPlace() {
            RuleChange addJava =
                    RuleChange.of(RuleTarget.TITLE_OVERRIDE, ChangeOp.ADD, null, null, new RuleValue.TitleWord("Java"));

            assertThat(addJava.applyTo(TITLE_RULES)).isInstanceOf(InPlace.class);
        }

        @Test
        void applyTo_removeWordGone_isInPlace() {
            TitleRules without = new TitleRules(List.of("java"), List.of("junior"), List.of("java"));

            assertThat(RuleProposalFixture.DROP_ENTWICKLER.applyTo(without)).isInstanceOf(InPlace.class);
        }

        @Test
        void applyTo_updateOfWordReplacedSince_isInPlace() {
            TitleRules replaced = new TitleRules(List.of("java"), List.of("junior*"), List.of());

            assertThat(JUNIOR_PREFIX.applyTo(replaced)).isInstanceOf(InPlace.class);
        }

        @Test
        void applyTo_updateOfWordGoneOtherwise_isOutdated() {
            TitleRules otherwise = new TitleRules(List.of("java"), List.of("intern"), List.of());

            assertThat(JUNIOR_PREFIX.applyTo(otherwise)).isInstanceOf(Outdated.class);
        }

        @Test
        void applyTo_updateFailWord_replacesIt() {
            TitleRules changed = changed(JUNIOR_PREFIX.applyTo(TITLE_RULES));

            assertThat(changed.fail()).containsExactly("junior*");
        }
    }

    @Nested
    class Shape {

        @Test
        void of_addWithKey_isRefused() {
            assertThatThrownBy(() -> RuleChange.of(RuleTarget.HARD_RULE, ChangeOp.ADD, "office", null, OFFICE_VALUE))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An add has neither key nor before, only after");
        }

        @Test
        void of_addHardRuleWithOwnKey_isRefused() {
            assertThatThrownBy(() -> RuleChange.of(RuleTarget.HARD_RULE, ChangeOp.ADD, null, null, OFFICE_VALUE))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("A rule to add gets its key when it is applied");
        }

        @Test
        void of_removeWithoutBefore_isRefused() {
            assertThatThrownBy(() -> RuleChange.of(RuleTarget.TITLE_PASS, ChangeOp.REMOVE, "java", null, null))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A change of op remove needs before");
        }

        @Test
        void of_wordForHardRule_isRefused() {
            assertThatThrownBy(() -> RuleChange.of(
                            RuleTarget.HARD_RULE, ChangeOp.ADD, null, null, new RuleValue.TitleWord("java")))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A rule of hard_rule is given in the wrong format");
        }

        @Test
        void of_updateThatChangesNothing_isRefused() {
            assertThatThrownBy(() ->
                            RuleChange.of(RuleTarget.HARD_RULE, ChangeOp.UPDATE, "office", OFFICE_VALUE, OFFICE_VALUE))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The update changes nothing: after is the same as before");
        }

        @Test
        void of_updateToAnotherKey_isRefused() {
            assertThatThrownBy(() -> RuleChange.of(
                            RuleTarget.HARD_RULE,
                            ChangeOp.UPDATE,
                            "office",
                            OFFICE_VALUE,
                            new RuleValue.HardRuleValue("office_days", "Office", "Five days", null, null)))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The rule 'office_days' is not the rule of key 'office': the key of a rule does not "
                            + "change");
        }

        @Test
        void fingerprint_wordsOfOneNormalForm_areSame() {
            RuleChange lower = RuleChange.of(
                    RuleTarget.TITLE_OVERRIDE, ChangeOp.ADD, null, null, new RuleValue.TitleWord("kotlin"));
            RuleChange upper = RuleChange.of(
                    RuleTarget.TITLE_OVERRIDE, ChangeOp.ADD, null, null, new RuleValue.TitleWord("Kotlin"));

            assertThat(upper.fingerprint()).isEqualTo(lower.fingerprint());
        }

        @Test
        void fingerprint_otherTarget_differs() {
            RuleChange pass =
                    RuleChange.of(RuleTarget.TITLE_PASS, ChangeOp.ADD, null, null, new RuleValue.TitleWord("kotlin"));

            assertThat(pass.fingerprint()).isNotEqualTo(RuleProposalFixture.OVERRIDE_KOTLIN.fingerprint());
        }
    }
}
