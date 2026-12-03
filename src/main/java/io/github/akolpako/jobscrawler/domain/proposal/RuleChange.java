package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A change of one rule, in a structure the server applies as it is: no one types it again. Rules that hold
 * {@code before} are changed; rules that hold the result already need nothing; any other rules make it outdated.
 */
public sealed interface RuleChange permits RuleChange.Add, RuleChange.Remove, RuleChange.Update {

    RuleTarget target();

    ChangeOp op();

    /** The key of the rule: a hard rule's key, the number of a plus or minus, the word; empty for an add. */
    Optional<String> findKey();

    /** The rule as it is now; empty for an add. */
    Optional<RuleValue> findBefore();

    /** The rule as it becomes; empty for a remove. */
    Optional<RuleValue> findAfter();

    /**
     * Checks the parts a change of {@code op} has and has not: an add has only {@code after}, a remove {@code key}
     * and {@code before}, an update all three. A {@code before} or {@code after} without a key takes {@code key}.
     *
     * @throws InvalidValueException when a part is missing or extra, or a value does not fit the target
     */
    static RuleChange of(
            RuleTarget target,
            ChangeOp op,
            @Nullable String key,
            @Nullable RuleValue before,
            @Nullable RuleValue after) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(op, "op");
        return switch (op) {
            case ADD -> {
                if (key != null || before != null) {
                    throw new InvalidValueException("An add has neither key nor before, only after");
                }
                yield new Add(target, required(after, "after", op));
            }
            case REMOVE -> {
                if (after != null) {
                    throw new InvalidValueException("A remove has no after");
                }
                String named = required(key, "key", op);
                yield new Remove(target, named, keyed(required(before, "before", op), named));
            }
            case UPDATE -> {
                String named = required(key, "key", op);
                yield new Update(
                        target,
                        named,
                        keyed(required(before, "before", op), named),
                        keyed(required(after, "after", op), named));
            }
        };
    }

    /**
     * Two changes with the same fingerprint make the same change: the same target, op, key and rule after, compared
     * as the rules compare them (title words normalised).
     */
    default String fingerprint() {
        String keyPart = findKey()
                .map(name -> target().titleRule() ? TitleRules.normalized(name) : name)
                .orElse("");
        String afterPart = findAfter().map(RuleValue::content).orElse("");
        return String.join(RuleValue.FIELD_SEPARATOR, target().name(), op().name(), keyPart, afterPart);
    }

    /**
     * What this change does to the criteria: the changed criteria, the result in place already, or outdated.
     *
     * @throws InvalidValueException    when the changed criteria break a rule of the criteria
     * @throws IllegalArgumentException when the change is one of the title rules
     */
    default ChangeOutcome<Criteria> applyTo(Criteria criteria) {
        return switch (target()) {
            case HARD_RULE ->
                RuleEdit.apply(this, RuleEdit.hardRules(criteria.hardRules()))
                        .map(rules -> new Criteria(rules, criteria.plus(), criteria.minus(), criteria.notes()));
            case PLUS ->
                RuleEdit.apply(this, RuleEdit.scoredRules(criteria.plus()))
                        .map(rules -> new Criteria(criteria.hardRules(), rules, criteria.minus(), criteria.notes()));
            case MINUS ->
                RuleEdit.apply(this, RuleEdit.scoredRules(criteria.minus()))
                        .map(rules -> new Criteria(criteria.hardRules(), criteria.plus(), rules, criteria.notes()));
            case TITLE_PASS, TITLE_FAIL, TITLE_OVERRIDE ->
                throw new IllegalArgumentException("A change of the title rules does not apply to the criteria");
        };
    }

    /**
     * What this change does to the title rules: the changed rules, the result in place already, or outdated.
     *
     * @throws IllegalArgumentException when the change is one of the criteria
     */
    default ChangeOutcome<TitleRules> applyTo(TitleRules rules) {
        return switch (target()) {
            case TITLE_PASS ->
                RuleEdit.apply(this, RuleEdit.words(rules.pass()))
                        .map(words -> new TitleRules(words, rules.fail(), rules.overrides()));
            case TITLE_FAIL ->
                RuleEdit.apply(this, RuleEdit.words(rules.fail()))
                        .map(words -> new TitleRules(rules.pass(), words, rules.overrides()));
            case TITLE_OVERRIDE ->
                RuleEdit.apply(this, RuleEdit.words(rules.overrides()))
                        .map(words -> new TitleRules(rules.pass(), rules.fail(), words));
            case HARD_RULE, PLUS, MINUS ->
                throw new IllegalArgumentException("A change of the criteria does not apply to the title rules");
        };
    }

    /** A new rule; it gets its key (a hard rule's from its label, a plus or minus the next number) when applied. */
    record Add(RuleTarget target, RuleValue after) implements RuleChange {

        public Add {
            requireFits(target, after);
            if (!target.titleRule() && after.findKey().isPresent()) {
                throw new InvalidValueException("A rule to add gets its key when it is applied: leave out the key "
                        + "of a hard rule and the number of a plus or minus");
            }
        }

        @Override
        public ChangeOp op() {
            return ChangeOp.ADD;
        }

        @Override
        public Optional<String> findKey() {
            return Optional.empty();
        }

        @Override
        public Optional<RuleValue> findBefore() {
            return Optional.empty();
        }

        @Override
        public Optional<RuleValue> findAfter() {
            return Optional.of(after);
        }
    }

    record Remove(RuleTarget target, String key, RuleValue before) implements RuleChange {

        public Remove {
            requireFits(target, before);
            requireNamed(target, key, before);
        }

        @Override
        public ChangeOp op() {
            return ChangeOp.REMOVE;
        }

        @Override
        public Optional<String> findKey() {
            return Optional.of(key);
        }

        @Override
        public Optional<RuleValue> findBefore() {
            return Optional.of(before);
        }

        @Override
        public Optional<RuleValue> findAfter() {
            return Optional.empty();
        }
    }

    /** A rule changed in place; a hard rule, plus or minus keeps its key, a title word is replaced by another. */
    record Update(RuleTarget target, String key, RuleValue before, RuleValue after) implements RuleChange {

        public Update {
            requireFits(target, before);
            requireFits(target, after);
            requireNamed(target, key, before);
            if (!target.titleRule()) {
                requireNamed(target, key, after);
            }
            if (before.content().equals(after.content())) {
                throw new InvalidValueException("The update changes nothing: after is the same as before");
            }
        }

        @Override
        public ChangeOp op() {
            return ChangeOp.UPDATE;
        }

        @Override
        public Optional<String> findKey() {
            return Optional.of(key);
        }

        @Override
        public Optional<RuleValue> findBefore() {
            return Optional.of(before);
        }

        @Override
        public Optional<RuleValue> findAfter() {
            return Optional.of(after);
        }
    }

    private static <T> T required(@Nullable T value, String part, ChangeOp op) {
        if (value == null) {
            throw new InvalidValueException("A change of op " + op.name().toLowerCase(Locale.ROOT) + " needs " + part);
        }
        return value;
    }

    private static RuleValue keyed(RuleValue value, String key) {
        return value.findKey().isPresent() ? value : value.withKey(key);
    }

    private static void requireFits(RuleTarget target, RuleValue value) {
        if (!value.fits(target)) {
            throw new InvalidValueException(
                    "A rule of " + target.name().toLowerCase(Locale.ROOT) + " is given in the wrong format");
        }
    }

    private static void requireNamed(RuleTarget target, String key, RuleValue value) {
        String own = value.findKey().orElse("");
        boolean same =
                target.titleRule() ? TitleRules.normalized(own).equals(TitleRules.normalized(key)) : own.equals(key);
        if (!same) {
            throw new InvalidValueException(
                    "The rule '" + own + "' is not the rule of key '" + key + "': the key of a rule does not change");
        }
    }
}
