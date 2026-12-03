package io.github.akolpako.jobscrawler.adapter.out.source.swissdevjobs;

import io.github.akolpako.jobscrawler.domain.duplicate.PostingFacts;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * {@code GET /api/jobWithUrl/<jobUrl>}, the fields the adapter reads. Every field may be missing. The text fields are
 * plain text, lines through {@code \n}, list items with {@code "- "}.
 *
 * @param isDisabledOrOutdated {@code true} once the posting is taken down; {@code null} when the answer lacks it
 * @param redirectJobUrl       the posting on the employer's site
 * @param expLevel             for example {@code Senior}, {@code Regular}
 * @param jobType              for example {@code Full-Time}
 */
record JobWithUrl(
        @Nullable String jobUrl,
        @Nullable Boolean isDisabledOrOutdated,
        @Nullable String description,
        @Nullable String responsibilitiesTextArea,
        @Nullable String requirementsMustTextArea,
        @Nullable String requirementsNiceTextArea,
        @Nullable String redirectJobUrl,
        @Nullable String expLevel,
        @Nullable String jobType) {

    /** The non-empty text fields in the order the site shows them; empty when all are empty. */
    String text() {
        return Stream.of(description, responsibilitiesTextArea, requirementsMustTextArea, requirementsNiceTextArea)
                .map(JobWithUrl::stripped)
                .filter(part -> !part.isEmpty())
                .collect(Collectors.joining("\n"));
    }

    /** {@code Experience level: Senior} and {@code Employment type: Full-Time}, those the answer gives. */
    Stream<String> facts() {
        return Stream.of(fact(PostingFacts.EXPERIENCE_LEVEL, expLevel), fact(PostingFacts.EMPLOYMENT_TYPE, jobType))
                .filter(line -> !line.isEmpty());
    }

    private static String fact(String name, @Nullable String value) {
        String text = stripped(value);
        return text.isEmpty() ? "" : name + ": " + text;
    }

    private static String stripped(@Nullable String value) {
        return value == null ? "" : value.strip();
    }
}
