package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Objects;

/** The candidate the rules chose and their decision on it. */
public record DuplicateChoice(DuplicateCandidate candidate, PairDecision decision) {

    public DuplicateChoice {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(decision, "decision");
    }
}
