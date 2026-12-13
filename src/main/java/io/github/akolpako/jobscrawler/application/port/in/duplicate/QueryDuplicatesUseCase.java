package io.github.akolpako.jobscrawler.application.port.in.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Reads the duplicates for the UI and the agent: the journal of decisions, the groups and the texts side by side. */
public interface QueryDuplicatesUseCase {

    /**
     * The pairs of the journal by their latest entry, newest first.
     *
     * @param verdicts the verdicts of the latest entries to list; empty for all
     */
    ResultPage<DuplicatePair> pairs(Set<JournalVerdict> verdicts, Paging paging);

    /**
     * The number of all pairs of the journal by the verdict of their latest entry, to number the filters of
     * {@link #pairs}; a verdict no pair has is left out.
     */
    Map<JournalVerdict, Long> pairCounts();

    /**
     * The entries with vacancy {@code vacancyId}, oldest first.
     *
     * @param otherId {@code null} for the entries of every pair of the vacancy, or the other vacancy of one pair
     */
    List<DuplicateDecision> decisions(String vacancyId, @Nullable String otherId);

    /**
     * The group of similar vacancies {@code vacancyId} belongs to, itself included, earliest found first: every
     * vacancy reached through merges and links to earlier vacancies, in either direction. A vacancy the user said is
     * not a duplicate is linked no more and is not in the group. A link to a vacancy no longer stored is passed over.
     *
     * @throws UnknownVacancyException when no vacancy has the id
     */
    List<RelatedVacancy> related(String vacancyId);

    /**
     * The texts of two vacancies, any two, marked as the check for duplicates compares them.
     *
     * @throws UnknownVacancyException when either vacancy is not stored
     * @throws InvalidValueException   when both ids are the same
     */
    VacancyComparison compare(String vacancyId, String otherId);
}
