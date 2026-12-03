package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue.HardRuleValue;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue.ScoredRuleValue;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue.TitleWord;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/** Applies a change to one list of rules. */
final class RuleEdit {

    private RuleEdit() {}

    /** One list of rules as a change reads and writes it. */
    interface Rules<T> {

        List<T> items();

        /** The value of an item, to compare with a change's. */
        RuleValue valueOf(T item);

        /** @param key the key of the rule; {@code null} for a rule to add, which gets a new one */
        T make(RuleValue value, @Nullable String key);
    }

    static <T> ChangeOutcome<List<T>> apply(RuleChange change, Rules<T> rules) {
        List<T> items = new ArrayList<>(rules.items());
        return switch (change) {
            case RuleChange.Add add -> {
                if (holds(rules, add.target(), add.after())) {
                    yield new ChangeOutcome.InPlace<>();
                }
                items.add(rules.make(add.after(), null));
                yield new ChangeOutcome.Changed<>(List.copyOf(items));
            }
            case RuleChange.Remove remove -> {
                OptionalInt index = named(rules, remove.target(), remove.key());
                if (index.isEmpty()) {
                    yield new ChangeOutcome.InPlace<>();
                }
                if (!rules.valueOf(items.get(index.getAsInt()))
                        .content()
                        .equals(remove.before().content())) {
                    yield new ChangeOutcome.Outdated<>();
                }
                items.remove(index.getAsInt());
                yield new ChangeOutcome.Changed<>(List.copyOf(items));
            }
            case RuleChange.Update update -> {
                OptionalInt index = named(rules, update.target(), update.key());
                boolean asBefore = index.isPresent()
                        && rules.valueOf(items.get(index.getAsInt()))
                                .content()
                                .equals(update.before().content());
                if (asBefore) {
                    items.set(index.getAsInt(), rules.make(update.after(), update.key()));
                    yield new ChangeOutcome.Changed<>(List.copyOf(items));
                }
                yield holds(rules, update.target(), update.after())
                        ? new ChangeOutcome.InPlace<>()
                        : new ChangeOutcome.Outdated<>();
            }
        };
    }

    /**
     * Whether the rules hold {@code value}: an item named by its key, or by any key for a rule to add without one,
     * with its content.
     */
    private static <T> boolean holds(Rules<T> rules, RuleTarget target, RuleValue value) {
        return rules.items().stream()
                .map(rules::valueOf)
                .filter(now ->
                        value.findKey().map(key -> sameKey(target, now, key)).orElse(true))
                .anyMatch(now -> now.content().equals(value.content()));
    }

    /** The item named {@code key}. */
    private static <T> OptionalInt named(Rules<T> rules, RuleTarget target, String key) {
        List<T> items = rules.items();
        return IntStream.range(0, items.size())
                .filter(index -> sameKey(target, rules.valueOf(items.get(index)), key))
                .findFirst();
    }

    private static boolean sameKey(RuleTarget target, RuleValue now, String key) {
        String nowKey = now.findKey().orElseThrow();
        return target.titleRule()
                ? TitleRules.normalized(nowKey).equals(TitleRules.normalized(key))
                : nowKey.equals(key);
    }

    static Rules<HardRule> hardRules(List<HardRule> rules) {
        return new Rules<>() {
            @Override
            public List<HardRule> items() {
                return rules;
            }

            @Override
            public RuleValue valueOf(HardRule item) {
                return HardRuleValue.of(item);
            }

            @Override
            public HardRule make(RuleValue value, @Nullable String key) {
                HardRuleValue rule = (HardRuleValue) value;
                Set<String> taken = rules.stream().map(HardRule::key).collect(Collectors.toSet());
                return rule.toRule(key != null ? key : HardRule.keyFor(rule.label(), taken));
            }
        };
    }

    static Rules<Rule> scoredRules(List<Rule> rules) {
        return new Rules<>() {
            @Override
            public List<Rule> items() {
                return rules;
            }

            @Override
            public RuleValue valueOf(Rule item) {
                return ScoredRuleValue.of(item);
            }

            @Override
            public Rule make(RuleValue value, @Nullable String key) {
                ScoredRuleValue rule = (ScoredRuleValue) value;
                int next = rules.stream().mapToInt(Rule::n).max().orElse(0) + 1;
                return rule.toRule(key != null ? Integer.parseInt(key) : next);
            }
        };
    }

    static Rules<String> words(List<String> words) {
        return new Rules<>() {
            @Override
            public List<String> items() {
                return words;
            }

            @Override
            public RuleValue valueOf(String item) {
                return new TitleWord(item);
            }

            @Override
            public String make(RuleValue value, @Nullable String key) {
                return ((TitleWord) value).word();
            }
        };
    }
}
