package io.github.akolpako.jobscrawler.application.port.in.duplicate;

import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy of a group of similar ones, with the tie that holds it in the group: merged into its primary, or linked
 * to an earlier vacancy by {@link Vacancy#duplicateOf()}. The vacancy others are tied to has no tie of its own.
 *
 * @param decision the latest entry of the journal on the pair of its tie; {@code null} when it has no tie, or the tie
 *                 was made before the journal
 */
public record RelatedVacancy(Vacancy vacancy, @Nullable DuplicateDecision decision) {

    public RelatedVacancy {
        Objects.requireNonNull(vacancy, "vacancy");
    }

    /** The vacancy it is merged into or linked to. */
    public Optional<String> tiedTo() {
        Optional<String> primary = vacancy.mergedInto();
        if (primary.isPresent()) {
            return primary;
        }
        return Optional.ofNullable(vacancy.duplicateOf()).map(DuplicateLink::vacancyId);
    }
}
