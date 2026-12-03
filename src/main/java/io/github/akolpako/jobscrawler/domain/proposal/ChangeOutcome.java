package io.github.akolpako.jobscrawler.domain.proposal;

import java.util.Objects;
import java.util.function.Function;

/**
 * What a change does to the rules as they are now: changes them, finds them holding its result already, or finds
 * the rule changed otherwise since the proposal.
 */
public sealed interface ChangeOutcome<T> permits ChangeOutcome.Changed, ChangeOutcome.InPlace, ChangeOutcome.Outdated {

    /** This outcome with the changed rules turned by {@code mapper}. */
    <R> ChangeOutcome<R> map(Function<T, R> mapper);

    /** The rules are not what the change starts from: it applies. */
    record Changed<T>(T rules) implements ChangeOutcome<T> {

        public Changed {
            Objects.requireNonNull(rules, "rules");
        }

        @Override
        public <R> ChangeOutcome<R> map(Function<T, R> mapper) {
            return new Changed<>(mapper.apply(rules));
        }
    }

    /** The rules hold the result of the change already: a rule to add is there, one to remove gone. */
    record InPlace<T>() implements ChangeOutcome<T> {

        @Override
        public <R> ChangeOutcome<R> map(Function<T, R> mapper) {
            return new InPlace<>();
        }
    }

    /** The rule changed since otherwise: neither {@code before} nor the result. */
    record Outdated<T>() implements ChangeOutcome<T> {

        @Override
        public <R> ChangeOutcome<R> map(Function<T, R> mapper) {
            return new Outdated<>();
        }
    }
}
