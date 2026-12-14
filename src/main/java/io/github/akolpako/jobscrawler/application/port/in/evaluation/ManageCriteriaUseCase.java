package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.List;
import java.util.Optional;

/**
 * The user's criteria and their versions. Every save makes a new version. Saving with reevaluation sends
 * vacancies {@code passed}, {@code new} and {@code filtered} with an older version back to {@code fetched}, if they
 * were posted at most {@code settings.reevaluateDays} days ago; those filtered out by a blocked company stay. A save
 * that changes only the weights of the pluses and minuses evaluates nothing again: every vacancy evaluated with
 * criteria of the same rules moves over to the new version, and the rated ones get a new score.
 */
public interface ManageCriteriaUseCase {

    /** The newest version; empty until criteria are saved. */
    Optional<CriteriaVersion> active();

    /** Newest first. */
    List<CriteriaVersion> versions();

    /**
     * How many vacancies a save with reevaluation would send back now, for the user to decide.
     *
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    int reevaluationCount();

    /**
     * How many vacancies a save of {@code criteria} with reevaluation would send back if the settings kept
     * {@code reevaluateDays}: what an import of a configuration with these criteria and settings does. None when the
     * rules are those of the active version, as a save then only moves the vacancies over.
     */
    int reevaluationCount(Criteria criteria, int reevaluateDays);

    /**
     * @param reevaluate {@code false} to keep the evaluated vacancies as they are, for a change of wording; ignored
     *                   when only the weights changed
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    CriteriaSaved save(Criteria criteria, boolean reevaluate);

    /**
     * Saves with reevaluation as {@link #save(Criteria, boolean)} does, sending back the vacancies posted at most
     * {@code reevaluateDays} days ago: for a caller that writes the settings only after the criteria.
     */
    CriteriaSaved save(Criteria criteria, int reevaluateDays);

    /**
     * Saves criteria made from version {@code over} as {@link #save(Criteria, boolean)} does, only while
     * {@code over} is still the active version, so that a save in between is not undone.
     *
     * @param over {@code 0} for criteria made while none were saved yet
     * @throws ConcurrentUpdateException     when another version is active by now, or another save takes the next
     *                                       number first
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    CriteriaSaved saveOver(int over, Criteria criteria, boolean reevaluate);

    /**
     * Scores the ratings stored before scores with the weights of the version each was rated with, keeping
     * their pluses and minuses. A schema step; nothing to do the second time.
     *
     * @return how many vacancies got a score
     */
    int scoreUnscored();
}
