package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.Objects;
import java.util.Set;

/**
 * Another vacancy of the same company that this one may repeat, found by the check for duplicates when this one's
 * text came. The link is for showing the two side by side; neither vacancy is hidden by it.
 *
 * @param vacancyId  the other vacancy, stored earlier
 * @param similarity how much of the shorter text the other one contains, from 0 to 1; links made before the
 *                   containment hold the Jaccard similarity of the two texts
 */
public record DuplicateLink(String vacancyId, double similarity, Kind kind) {

    public DuplicateLink {
        Texts.requireNonBlank(vacancyId, "vacancyId");
        if (similarity < 0 || similarity > 1) {
            throw new IllegalArgumentException("similarity must be from 0 to 1, not " + similarity);
        }
        Objects.requireNonNull(kind, "kind");
    }

    /** The statuses in which a doubtful vacancy is still a pair to decide: before the user decided on it. */
    private static final Set<VacancyStatus> PAIR_OPEN =
            Set.of(VacancyStatus.FETCHED, VacancyStatus.PASSED, VacancyStatus.NEW);

    /** A doubtful link of a vacancy in {@code status} waits for the user to merge the pair or keep it apart. */
    public boolean waitsForUser(VacancyStatus status) {
        return kind == Kind.DOUBTFUL && PAIR_OPEN.contains(status);
    }

    public enum Kind {
        /**
         * Maybe one vacancy, maybe two: alike on another site, or the same title on one site. The user merges the
         * pair or says it is not a duplicate.
         */
        DOUBTFUL,
        /**
         * On the same site under another number, the texts alike, both listed at once: the employer hires twice, for
         * two teams, cities or levels. Two vacancies.
         */
        PARALLEL,
        /**
         * The same vacancy posted again under another number, the other one taken down or no longer listed, or
         * closed on another site: it goes through the pipeline anew.
         */
        REPOSTED
    }
}
