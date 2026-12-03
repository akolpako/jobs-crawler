package io.github.akolpako.jobscrawler.domain.vacancy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * A vacancy with the vacancies merged into it: one vacancy found on several sites or posted again. The group is listed
 * while any of its postings is, and the primary closes only when the sites took down every posting of the group.
 *
 * @param primary the vacancy the others are merged into, itself not merged
 * @param merged  the vacancies merged into {@code primary}
 */
public record VacancyGroup(Vacancy primary, List<Vacancy> merged) {

    public VacancyGroup {
        Objects.requireNonNull(primary, "primary");
        String primaryId = Objects.requireNonNull(primary.id(), "primary is not stored");
        if (primary.status() == VacancyStatus.MERGED) {
            throw new IllegalArgumentException("Vacancy " + primaryId + " is merged itself, not a primary");
        }
        merged = List.copyOf(merged);
        for (Vacancy vacancy : merged) {
            if (vacancy.mergedInto().filter(primaryId::equals).isEmpty()) {
                throw new IllegalArgumentException("Vacancy " + vacancy.id() + " is not merged into " + primaryId);
            }
        }
    }

    /** The postings of every vacancy of the group, the primary's first. */
    public Stream<SourceRef> postings() {
        return members().flatMap(vacancy -> vacancy.sources().stream());
    }

    /**
     * Site {@code source} took down its posting of member {@code memberId}. The member marks it gone; when no posting
     * of the group is left, the primary closes too, if its status closes at all.
     *
     * @return the vacancies to store, in this order: the member first, the closed primary after it
     * @throws IllegalArgumentException when no vacancy of the group has the id, or it was not found on {@code source}
     */
    public List<Vacancy> takenDown(String memberId, String source, Instant now) {
        Vacancy member = members()
                .filter(vacancy -> memberId.equals(vacancy.id()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Vacancy " + memberId + " is not in the group of " + primary.id()));
        member.takePostingDown(source, now);
        List<Vacancy> changed = new ArrayList<>(List.of(member));
        if (Vacancy.CLOSABLE.contains(primary.status()) && postings().allMatch(SourceRef::gone)) {
            primary.close(now);
            if (member != primary) {
                changed.add(primary);
            }
        }
        return changed;
    }

    private Stream<Vacancy> members() {
        return Stream.concat(Stream.of(primary), merged.stream());
    }
}
