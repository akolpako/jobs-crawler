package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Pipeline-wide settings, one per installation.
 *
 * @param companySuffixes legal suffixes dropped when company names are compared, see {@link CompanyNames}
 * @param reevaluateDays  after the criteria change, vacancies posted at most this many days ago are evaluated again;
 *                        at least 1
 * @param dedupThreshold  the containment of one text in another from which two postings of one company make a
 *                        strong pair, merged when they are on different sites; above 0, at most 1
 * @param dedupWords      the level words and the labels of reference numbers that the check for duplicates reads
 * @param schedule        when collections start on their own
 * @param language        the main language
 * @param version         the optimistic lock version of the stored settings; {@code null} until they are
 *                        saved
 */
public record Settings(
        TitleRules titleRules,
        List<String> companySuffixes,
        int reevaluateDays,
        double dedupThreshold,
        DuplicateWords dedupWords,
        Schedule schedule,
        MainLanguage language,
        @Nullable Long version) {

    /** Fills settings stored before the field existed. */
    public static final List<String> DEFAULT_COMPANY_SUFFIXES = List.of("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)");

    /** Fills settings stored before the field existed. */
    public static final int DEFAULT_REEVALUATE_DAYS = 60;

    /** Fills settings stored before the field existed. */
    public static final double DEFAULT_DEDUP_THRESHOLD = 0.9;

    public Settings {
        Objects.requireNonNull(titleRules, "titleRules");
        companySuffixes = new CompanyNames(companySuffixes).suffixes();
        if (reevaluateDays < 1) {
            throw new InvalidValueException("reevaluateDays must be at least 1");
        }
        if (!(dedupThreshold > 0 && dedupThreshold <= 1)) {
            throw new InvalidValueException("dedupThreshold must be above 0 and at most 1");
        }
        Objects.requireNonNull(dedupWords, "dedupWords");
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(language, "language");
    }

    /** These settings written over the stored {@code version}. */
    public Settings withVersion(@Nullable Long version) {
        return new Settings(
                titleRules, companySuffixes, reevaluateDays, dedupThreshold, dedupWords, schedule, language, version);
    }

    /** These settings with other title rules, over the same version. */
    public Settings withTitleRules(TitleRules titleRules) {
        return new Settings(
                titleRules, companySuffixes, reevaluateDays, dedupThreshold, dedupWords, schedule, language, version);
    }

    /** Compares company names with this installation's suffixes. */
    public CompanyNames companyNames() {
        return new CompanyNames(companySuffixes);
    }
}
