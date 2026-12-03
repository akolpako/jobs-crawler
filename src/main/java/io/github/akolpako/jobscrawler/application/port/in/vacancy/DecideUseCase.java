package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;

/** The user's decisions on vacancies. */
public interface DecideUseCase {

    /**
     * The reasons to reject a vacancy, from the active criteria (hard rules that reject, then minuses): those
     * rejected for most often in the last 30 days first, the rest in the order of the criteria, {@code other} always
     * last; each with how many vacancies the user rejected for it in those 30 days. Only {@code other} before
     * criteria are saved.
     */
    List<ReasonInUse> rejectReasons();

    /**
     * The texts of the agent's {@code other} marks on vacancies evaluated in the last 30 days, most frequent first,
     * then the latest first: one that comes three times or more is a hard rule to suggest.
     */
    List<OtherMarkInUse> otherMarks();

    /**
     * @param by {@link Actor#USER} from the UI, {@link Actor#AGENT} when the agent passes on what the user said
     * @return the vacancy as stored
     * @throws UnknownVacancyException  when no vacancy has the id
     * @throws IllegalTransitionException    when the vacancy's status does not allow the decision
     * @throws InvalidValueException when a rejection names a reason of no {@link #rejectReasons()}
     */
    Vacancy decide(String vacancyId, Decision decision, Actor by);

    /**
     * Records the preparation of an application by the skill: {@code shortlisted} to {@code preparing} with the
     * paths, {@code preparing} to {@code prepared}; the same status again only updates the paths and the check of the
     * CV.
     *
     * @return the vacancy as stored
     * @throws UnknownVacancyException when no vacancy has the id
     * @throws IllegalTransitionException   when the vacancy's status does not allow the step
     * @throws InvalidValueException when the check of the CV is of a file that is not a {@code cv} file of the
     *                               preparation
     */
    Vacancy prepare(String vacancyId, PreparationUpdate update, Actor by);

    /**
     * Puts a rated {@code new} vacancy on the watch list or takes it off: the review shows it in the watch list or in
     * its band, with the same rating.
     *
     * @return the vacancy as stored
     * @throws UnknownVacancyException    when no vacancy has the id
     * @throws IllegalTransitionException when the vacancy is not {@code new}
     */
    Vacancy watch(String vacancyId, boolean watched);

    /**
     * Adds the user's note to a vacancy in any status; the status does not change.
     *
     * @return the vacancy as stored
     * @throws UnknownVacancyException  when no vacancy has the id
     * @throws InvalidValueException when the note is blank
     */
    Vacancy addNote(String vacancyId, String note);
}
