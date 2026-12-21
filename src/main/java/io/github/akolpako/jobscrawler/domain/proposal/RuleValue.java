package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** A rule as a change names it, in the rule's own format; checked by the rule's own constructor. */
public sealed interface RuleValue permits RuleValue.HardRuleValue, RuleValue.ScoredRuleValue, RuleValue.TitleWord {

    /** The key that names the rule in its list; empty for a rule to add, which gets one when it is applied. */
    Optional<String> findKey();

    /** The text the value is compared by: every field but the key. */
    String content();

    /** Whether the value fits the list of {@code target}. */
    boolean fits(RuleTarget target);

    /** This value naming the rule {@code key}. */
    RuleValue withKey(String key);

    /**
     * A hard rule of the criteria.
     *
     * @param key {@code null} for a rule to add: it is made of the label when the change is applied
     * @param countries ISO codes of the countries the rule allows places in; empty when it names none
     */
    record HardRuleValue(
            @Nullable String key,
            String label,
            @Nullable String fail,
            @Nullable String unclear,
            @Nullable String pass,
            List<String> countries)
            implements RuleValue {

        private static final String PLACEHOLDER_KEY = "rule";

        public HardRuleValue {
            Criteria.HardRule checked =
                    new Criteria.HardRule(key == null ? PLACEHOLDER_KEY : key, label, fail, unclear, pass, countries);
            label = checked.label();
            fail = checked.fail();
            unclear = checked.unclear();
            pass = checked.pass();
            countries = checked.countries();
        }

        /** A value that names no countries. */
        public HardRuleValue(
                @Nullable String key,
                String label,
                @Nullable String fail,
                @Nullable String unclear,
                @Nullable String pass) {
            this(key, label, fail, unclear, pass, List.of());
        }

        public static HardRuleValue of(Criteria.HardRule rule) {
            return new HardRuleValue(
                    rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass(), rule.countries());
        }

        Criteria.HardRule toRule(String key) {
            return new Criteria.HardRule(key, label, fail, unclear, pass, countries);
        }

        @Override
        public Optional<String> findKey() {
            return Optional.ofNullable(key);
        }

        @Override
        public String content() {
            return String.join(
                    FIELD_SEPARATOR,
                    label,
                    String.valueOf(fail),
                    String.valueOf(unclear),
                    String.valueOf(pass),
                    String.join(",", countries));
        }

        @Override
        public boolean fits(RuleTarget target) {
            return target == RuleTarget.HARD_RULE;
        }

        @Override
        public RuleValue withKey(String key) {
            return new HardRuleValue(key, label, fail, unclear, pass, countries);
        }
    }

    /**
     * A plus or a minus of the criteria.
     *
     * @param n {@code null} for a rule to add: it gets the number after the highest when the change is applied
     */
    record ScoredRuleValue(
            @Nullable Integer n,
            String text,
            int weight,
            @Nullable String label) implements RuleValue {

        public ScoredRuleValue {
            Criteria.Rule checked = new Criteria.Rule(n == null ? 1 : n, text, weight, label);
            text = checked.text();
            label = checked.label();
        }

        public static ScoredRuleValue of(Criteria.Rule rule) {
            return new ScoredRuleValue(rule.n(), rule.text(), rule.weight(), rule.label());
        }

        Criteria.Rule toRule(int n) {
            return new Criteria.Rule(n, text, weight, label);
        }

        @Override
        public Optional<String> findKey() {
            return Optional.ofNullable(n).map(String::valueOf);
        }

        @Override
        public String content() {
            return String.join(FIELD_SEPARATOR, text, String.valueOf(weight), String.valueOf(label));
        }

        @Override
        public boolean fits(RuleTarget target) {
            return target == RuleTarget.PLUS || target == RuleTarget.MINUS;
        }

        @Override
        public RuleValue withKey(String key) {
            try {
                return new ScoredRuleValue(Integer.valueOf(key), text, weight, label);
            } catch (NumberFormatException e) {
                throw new InvalidValueException(ProposalRefusal.SCORED_KEY.with(key), e);
            }
        }
    }

    /** A word of a list of the title rules; it is its own key. */
    record TitleWord(String word) implements RuleValue {

        public TitleWord {
            word = new TitleRules(List.of(word), List.of(), List.of()).pass().getFirst();
        }

        @Override
        public Optional<String> findKey() {
            return Optional.of(word);
        }

        @Override
        public String content() {
            return TitleRules.normalized(word);
        }

        @Override
        public boolean fits(RuleTarget target) {
            return target.titleRule();
        }

        @Override
        public RuleValue withKey(String key) {
            return this;
        }
    }

    /** Separates the fields of {@link #content()}. */
    String FIELD_SEPARATOR = "\u001f";
}
