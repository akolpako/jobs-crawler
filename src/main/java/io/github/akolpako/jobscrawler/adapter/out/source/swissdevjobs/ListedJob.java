package io.github.akolpako.jobscrawler.adapter.out.source.swissdevjobs;

import java.time.OffsetDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One live posting of {@code GET /api/jobsLight}, the fields the adapter reads. Every field may be missing.
 *
 * @param jobUrl       the posting's address on the site, its id for the adapter
 * @param actualCity   the city of the office, for example {@code Cham}
 * @param cityCategory the region the site files it under, for example {@code Zug}
 * @param activeFrom   when the posting went live, again after a relisting
 * @param language     the working language, for example {@code German}
 * @param workplace    {@code hybrid}, {@code remote} or {@code office}
 * @param jobType      for example {@code Full-Time}
 * @param logoImg      the file name of the employer's logo, for example {@code example-systems-ag-logo-1779906497563.jpg}
 */
record ListedJob(
        @Nullable String jobUrl,
        @Nullable String name,
        @Nullable String company,
        @Nullable String actualCity,
        @Nullable String cityCategory,
        @Nullable String techCategory,
        @Nullable List<String> technologies,
        @Nullable OffsetDateTime activeFrom,
        @Nullable Integer annualSalaryFrom,
        @Nullable Integer annualSalaryTo,
        @Nullable String language,
        @Nullable String workplace,
        @Nullable String jobType,
        @Nullable String logoImg) {}
