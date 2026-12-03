package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyGroup;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the group a vacancy belongs to. Two instances merging at once can leave a primary merged into another one for
 * a moment; the primary is then found by following the merges to the vacancy that is not merged.
 */
public final class VacancyGroups {

    private final VacancyRepository vacancies;

    public VacancyGroups(VacancyRepository vacancies) {
        this.vacancies = vacancies;
    }

    /**
     * The group of {@code member}: its primary, or itself when it is not merged, with every vacancy merged into it.
     *
     * @throws UnknownVacancyException when the primary is not stored
     */
    public VacancyGroup of(Vacancy member) {
        Vacancy primary = primaryOf(member);
        return new VacancyGroup(
                primary, vacancies.findMergedInto(Objects.requireNonNull(primary.id(), "stored vacancy has no id")));
    }

    /**
     * The vacancy {@code member} is merged into, or {@code member} itself when it is not merged.
     *
     * @throws UnknownVacancyException when the primary is not stored
     * @throws IllegalStateException   when the merges run in a circle
     */
    public Vacancy primaryOf(Vacancy member) {
        Vacancy current = member;
        Set<String> passed = new HashSet<>();
        Optional<String> next = current.mergedInto();
        while (next.isPresent()) {
            String id = next.get();
            if (!passed.add(id)) {
                throw new IllegalStateException("Vacancy " + member.id() + " is merged in a circle through " + id);
            }
            current = vacancies.findById(id).orElseThrow(() -> new UnknownVacancyException(id));
            next = current.mergedInto();
        }
        return current;
    }
}
