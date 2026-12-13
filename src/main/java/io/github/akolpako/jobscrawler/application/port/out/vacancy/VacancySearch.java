package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Which vacancies to list. Every condition narrows the result; an absent condition matches everything.
 *
 * @param statuses       any of these statuses; empty for every status
 * @param source         vacancies found on this source; {@code null} for every source
 * @param text           part of the role or the company, case ignored; {@code null} for no text condition
 * @param evaluatedSince vacancies whose last verdict of the agent came at or after this moment, for checking what
 *                       one evaluation filtered out; {@code null} for no such condition
 * @param group          rated vacancies in this band, without those on the watch list, with
 *                       {@value #WATCH_GROUP} the rated vacancies on the watch list, or with {@value #RATED_GROUP}
 *                       every rated vacancy, watched or not; {@code null} for any
 * @param companyId      vacancies of this stored company; {@code null} for any
 * @param criterion      vacancies the hard filter with this key filtered out, {@code company_blocked} included;
 *                       {@code null} for any
 * @param launchId       vacancies found by this start of the collector; {@code null} for any
 * @param untranslated   only vacancies the agent has neither translated nor found to be in English
 */
public record VacancySearch(
        Set<VacancyStatus> statuses,
        @Nullable String source,
        @Nullable String text,
        @Nullable Instant evaluatedSince,
        @Nullable String group,
        @Nullable String companyId,
        @Nullable String criterion,
        @Nullable String launchId,
        boolean untranslated) {

    public static final VacancySearch ALL = new VacancySearch(Set.of(), null, null);

    /** The group of the rated vacancies on the watch list, shown in the watch list of the review. */
    public static final String WATCH_GROUP = "watch";

    /** Every vacancy with a rating: all bands and the watch list, as the whole Rated list of Evaluate counts them. */
    public static final String RATED_GROUP = "rated";

    public VacancySearch {
        statuses = Set.copyOf(statuses);
    }

    /** Without the conditions on the evaluation, the company and the launch. */
    public VacancySearch(Set<VacancyStatus> statuses, @Nullable String source, @Nullable String text) {
        this(statuses, source, text, null);
    }

    /** Without the conditions on the group, the company, the criterion and the launch. */
    public VacancySearch(
            Set<VacancyStatus> statuses,
            @Nullable String source,
            @Nullable String text,
            @Nullable Instant evaluatedSince) {
        this(statuses, source, text, evaluatedSince, null, null, null, null, false);
    }
}
