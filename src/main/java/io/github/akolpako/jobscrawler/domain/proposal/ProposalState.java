package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;
import java.util.Optional;

/** Where a proposal stands; a decided one carries the user's answer. */
public sealed interface ProposalState
        permits ProposalState.Pending,
                ProposalState.Accepted,
                ProposalState.AlreadyInPlace,
                ProposalState.Rejected,
                ProposalState.Outdated {

    ProposalStatus status();

    /** The user's answer; empty while the proposal waits for it. */
    Optional<Decision> decision();

    record Pending() implements ProposalState {

        @Override
        public ProposalStatus status() {
            return ProposalStatus.PENDING;
        }

        @Override
        public Optional<Decision> decision() {
            return Optional.empty();
        }
    }

    /**
     * @param appliedTo the version the change went into: of the criteria for a change of the criteria, of the
     *                  settings for a change of the title rules
     */
    record Accepted(Decision answer, long appliedTo) implements ProposalState {

        public Accepted {
            Objects.requireNonNull(answer, "answer");
        }

        @Override
        public ProposalStatus status() {
            return ProposalStatus.ACCEPTED;
        }

        @Override
        public Optional<Decision> decision() {
            return Optional.of(answer);
        }
    }

    /**
     * Accepted when the rules held the result of the change already: nothing was written, no version made and no
     * vacancy sent back. Its status is {@code accepted}.
     */
    record AlreadyInPlace(Decision answer) implements ProposalState {

        public AlreadyInPlace {
            Objects.requireNonNull(answer, "answer");
        }

        @Override
        public ProposalStatus status() {
            return ProposalStatus.ACCEPTED;
        }

        @Override
        public Optional<Decision> decision() {
            return Optional.of(answer);
        }
    }

    /** Refused by the user, always with the user's words. */
    record Rejected(Decision answer) implements ProposalState {

        public Rejected {
            Objects.requireNonNull(answer, "answer");
            if (answer.reason() == null) {
                throw new InvalidValueException("A rejection needs the user's reason, in the user's words");
            }
        }

        @Override
        public ProposalStatus status() {
            return ProposalStatus.REJECTED;
        }

        @Override
        public Optional<Decision> decision() {
            return Optional.of(answer);
        }
    }

    /** Accepted after the rule had changed otherwise: nothing was applied. */
    record Outdated(Decision answer) implements ProposalState {

        public Outdated {
            Objects.requireNonNull(answer, "answer");
        }

        @Override
        public ProposalStatus status() {
            return ProposalStatus.OUTDATED;
        }

        @Override
        public Optional<Decision> decision() {
            return Optional.of(answer);
        }
    }
}
