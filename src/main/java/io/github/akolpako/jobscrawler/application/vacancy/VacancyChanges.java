package io.github.akolpako.jobscrawler.application.vacancy;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Changes one vacancy of a bulk pass with {@link OptimisticRetry}. */
public final class VacancyChanges {

    private VacancyChanges() {}

    /**
     * Applies {@code action} to {@code found} when it still {@code applies} and stores it. After a conflict the
     * vacancy is read again and checked again; one that is gone or no longer applies is left alone.
     *
     * @return whether the vacancy was changed
     */
    public static boolean change(
            VacancyRepository vacancies, Vacancy found, Predicate<Vacancy> applies, Consumer<Vacancy> action) {
        String id = Objects.requireNonNull(found.id(), "stored vacancy has no id");
        boolean[] first = {true};
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = first[0] ? found : vacancies.findById(id).orElse(null);
            first[0] = false;
            if (vacancy == null || !applies.test(vacancy)) {
                return false;
            }
            action.accept(vacancy);
            vacancies.update(vacancy);
            return true;
        });
    }

    /**
     * Reads vacancy {@code id} and changes it like {@link #change}: for a vacancy picked by a read that left out
     * parts of it.
     *
     * @return whether the vacancy was changed
     */
    public static boolean change(
            VacancyRepository vacancies, String id, Predicate<Vacancy> applies, Consumer<Vacancy> action) {
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(id).orElse(null);
            if (vacancy == null || !applies.test(vacancy)) {
                return false;
            }
            action.accept(vacancy);
            vacancies.update(vacancy);
            return true;
        });
    }
}
