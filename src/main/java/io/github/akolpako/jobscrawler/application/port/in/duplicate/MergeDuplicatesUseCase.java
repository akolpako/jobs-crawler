package io.github.akolpako.jobscrawler.application.port.in.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * The user's call on two vacancies that may be one: merge them, keep them apart, or split a merged one off. The
 * server merges postings with alike texts on its own; these are the pairs it left to the user and the merges the user
 * takes back. Each call is written to the journal of duplicates.
 */
public interface MergeDuplicatesUseCase {

    /**
     * Merges vacancy {@code vacancyId} into {@code intoId}, or into the vacancy it is linked to: it becomes a part of
     * that vacancy's group, keeps its postings and notes and leaves the review and the evaluation. A merge into a
     * merged vacancy goes to its primary; a primary merged away takes the vacancies merged into it along.
     *
     * @param intoId {@code null} for the vacancy of {@link Vacancy#duplicateOf()}
     * @param by     {@link Actor#USER} from the UI, {@link Actor#AGENT} when the agent passes on what the user said
     * @return the primary the vacancy is merged into, as stored
     * @throws UnknownVacancyException    when either vacancy is not stored
     * @throws InvalidValueException      when {@code intoId} is {@code null} and the vacancy is linked to none, or
     *                                    {@code intoId} is the vacancy itself or merged into it
     * @throws IllegalTransitionException when the user works on {@code vacancyId}: shortlisted, being prepared,
     *                                    prepared or applied to
     */
    Vacancy merge(String vacancyId, @Nullable String intoId, Actor by);

    /**
     * The vacancy does not repeat the one it is linked to: the link goes, both stay.
     *
     * @param by {@link Actor#USER} from the UI, {@link Actor#AGENT} when the agent passes on what the user said
     * @return the vacancy as stored
     * @throws UnknownVacancyException    when no vacancy has the id
     * @throws IllegalTransitionException when the vacancy is linked to none
     */
    Vacancy notDuplicate(String vacancyId, Actor by);

    /**
     * A merged vacancy is not the same as its primary after all: it leaves the group with no link left and goes back
     * to the evaluation, see {@link Vacancy#split}.
     *
     * @param by {@link Actor#USER} from the UI, {@link Actor#AGENT} when the agent passes on what the user said
     * @return the vacancy as stored
     * @throws UnknownVacancyException    when no vacancy has the id
     * @throws IllegalTransitionException when the vacancy is not merged
     */
    Vacancy split(String vacancyId, Actor by);
}
