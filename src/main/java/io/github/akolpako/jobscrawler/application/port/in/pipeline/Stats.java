package io.github.akolpako.jobscrawler.application.port.in.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Numbers of a period for the Digest, worked out from the history of the vacancies and the applications. Days are
 * of the pipeline ({@link PipelineCalendar}), both ends included. A vacancy counts once per number, even when it
 * went the same way twice, as after a change of the criteria. A posting merged into an earlier vacancy is part of that
 * one: it counts only as {@code merged}, and again like any other vacancy once it is split off.
 *
 * @param found         vacancies stored in the period
 * @param merged        of the postings stored in the period, those merged into an earlier vacancy now
 * @param fetched       vacancies whose text was downloaded in the period
 * @param passedFilters vacancies the hard filters passed in the period
 * @param filteredOut   vacancies the hard filters filtered out in the period
 * @param cardFiltered  vacancies rejected by their card in the period, before their text was downloaded
 * @param shortlisted   vacancies the user shortlisted in the period
 * @param rejected      vacancies the user rejected in the period
 * @param applied       applications sent in the period, also those outside the pipeline
 * @param appliedTotal  every application
 * @param funnel        how far the vacancies found in the period got
 * @param rejectReasons why the user rejected vacancies in the period, most frequent first, with the label the latest
 *                      rejection stored
 */
public record Stats(
        LocalDate from,
        LocalDate to,
        int found,
        int merged,
        int fetched,
        int passedFilters,
        int filteredOut,
        int cardFiltered,
        int shortlisted,
        int rejected,
        int applied,
        int appliedTotal,
        Funnel funnel,
        List<Reason> rejectReasons) {

    public Stats {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(funnel, "funnel");
        rejectReasons = List.copyOf(rejectReasons);
    }

    /**
     * Of the vacancies found in the period, how many ever reached each step, until now.
     *
     * @param passedTitle passed the title rules, at once or after they changed
     */
    public record Funnel(int found, int passedTitle, int fetched, int passedFilters, int shortlisted, int applied) {}

    /**
     * A reject reason and how often it occurred.
     *
     * @param label the label of the latest rejection with the key; the key in words for rejections before labels
     */
    public record Reason(String key, String label, int count) {

        public Reason {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }
}
