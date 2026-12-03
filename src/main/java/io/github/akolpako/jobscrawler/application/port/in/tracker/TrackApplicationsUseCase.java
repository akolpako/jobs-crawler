package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The user's applications. An applied vacancy records its own; these are for the others. */
public interface TrackApplicationsUseCase {

    /** Newest first. */
    List<Application> list();

    /**
     * A page of the applications, newest first, with the numbers of all of them. When the query names an anchor
     * that a stored application matches, the page is the one it stands on, under {@code all} if its segment does not
     * hold it and without the search if the search does not find it.
     */
    ApplicationPage page(ApplicationQuery query);

    /**
     * Records an application the user sent outside the pipeline, once: when a stored application, of the pipeline
     * or not, has the same link or the same company and role sent on the same day, that one is returned unchanged.
     * A new one is linked to the stored company the name or an alias matches, if any; no company is created.
     *
     * @throws InvalidValueException          when the day sent is after today, or a field breaks the rules of an
     *                                        application
     * @throws SettingsNotConfiguredException when the settings, which hold the company suffixes, are not configured
     */
    Registration register(ApplicationRegistration registration);

    /**
     * Changes a stored application. The application is written first and the preparation of its vacancy second, so
     * when the second write fails the call is repeated without the event.
     *
     * @param expectedVersion the version the client read; {@code null} rereads and tries again when another write
     *                        came first
     * @throws UnknownApplicationException  when no application has the id
     * @throws InvalidValueException        when a value breaks the rules of an application
     * @throws IllegalTransitionException   when the status cannot change so, or the paths move and the vacancy of the
     *                                      application is no longer applied to
     * @throws ConcurrentUpdateException    when the stored copy is not of {@code expectedVersion}, or every attempt
     *                                      lost to another write
     * @throws DuplicateApplicationException when another application outside the pipeline holds the new link, or the
     *                                       same company and role on the new day
     * @throws UnknownVacancyException      when the paths move and the vacancy of the application is gone
     */
    Application update(String id, ApplicationUpdate update, @Nullable Long expectedVersion);
}
