package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.Objects;

/**
 * An earlier vacancy of the company that the new one may repeat, with what the rules read about the pair.
 *
 * @param vacancyId the earlier vacancy, or the primary of its group
 */
public record DuplicateCandidate(String vacancyId, PairSignals signals, CandidateStanding standing) {

    public DuplicateCandidate {
        Texts.requireNonBlank(vacancyId, "vacancyId");
        Objects.requireNonNull(signals, "signals");
        Objects.requireNonNull(standing, "standing");
    }
}
