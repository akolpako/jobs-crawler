package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Vacancies in a state only an older version of the skill could set ({@code preparing}, {@code prepared}): the domain
 * no longer moves a vacancy there, so they are rebuilt the way a stored document of that version reads.
 */
public final class LegacyVacancies {

    private LegacyVacancies() {}

    /**
     * The vacancy moved by the agent to {@code next} at {@code at}, with that step in its history.
     *
     * @param idIfUnsaved the id the rebuilt vacancy takes when the given one has none yet
     */
    public static Vacancy movedTo(Vacancy vacancy, VacancyState next, Instant at, String idIfUnsaved) {
        List<StatusChange> history = new ArrayList<>(vacancy.history());
        history.add(new StatusChange(at, vacancy.status(), next.status(), Actor.AGENT, List.of(), null));
        String id = vacancy.id();
        return Vacancy.restore(snapshot(vacancy, id == null ? idIfUnsaved : id, next, history, vacancy.version()));
    }

    /** A stored vacancy moved by the agent to {@code next} at {@code at}, with that step in its history. */
    public static Vacancy movedTo(Vacancy stored, VacancyState next, Instant at) {
        return movedTo(stored, next, at, Objects.requireNonNull(stored.id(), "a stored vacancy has an id"));
    }

    /** The same vacancy under the id and version of the document it replaces. */
    public static Vacancy withId(Vacancy vacancy, String id, long version) {
        return Vacancy.restore(snapshot(vacancy, id, vacancy.state(), vacancy.history(), version));
    }

    private static VacancySnapshot snapshot(
            Vacancy vacancy, String id, VacancyState state, List<StatusChange> history, @Nullable Long version) {
        return new VacancySnapshot(
                id,
                vacancy.companyId(),
                vacancy.company(),
                vacancy.role(),
                vacancy.city(),
                vacancy.sources(),
                vacancy.text(),
                vacancy.attrs(),
                state,
                vacancy.evaluation(),
                history,
                vacancy.decisions(),
                vacancy.lease(),
                vacancy.translation(),
                vacancy.launchId(),
                vacancy.duplicateOf(),
                vacancy.placeIds(),
                vacancy.watched(),
                version);
    }
}
