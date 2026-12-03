package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The check of a CV file, flat: {@code method} is {@code resume_matcher} or {@code keywords}.
 *
 * @param extractability {@code full}, {@code partial} or {@code none}; only with {@code resume_matcher}
 * @param parseIssues    only with {@code resume_matcher}
 */
record CvCheckDocument(
        String method,
        String file,
        Instant checkedAt,
        @Nullable String extractability,
        @Nullable List<String> parseIssues,
        @Nullable List<String> gaps) {

    static final String RESUME_MATCHER = "resume_matcher";
    static final String KEYWORDS = "keywords";

    static CvCheckDocument from(CvCheck check) {
        return switch (check.result()) {
            case CvCheck.Parsed parsed ->
                new CvCheckDocument(
                        RESUME_MATCHER,
                        parsed.file(),
                        check.checkedAt(),
                        Keys.of(parsed.extractability()),
                        parsed.parseIssues(),
                        parsed.gaps());
            case CvCheck.WordsOnly words ->
                new CvCheckDocument(KEYWORDS, words.file(), check.checkedAt(), null, null, words.gaps());
        };
    }

    // A document the domain refuses is a fault of the store, not of a client.
    CvCheck toDomain() {
        try {
            return restore();
        } catch (InvalidValueException e) {
            throw new IllegalStateException("A stored CV check of " + file + " is broken: " + e.getMessage(), e);
        }
    }

    private CvCheck restore() {
        List<String> storedGaps = gaps;
        List<String> words = storedGaps == null ? List.of() : storedGaps;
        String storedExtractability = extractability;
        List<String> storedIssues = parseIssues;
        return switch (method) {
            case RESUME_MATCHER ->
                new CvCheck(
                        checkedAt,
                        new CvCheck.Parsed(
                                file,
                                Keys.parse(
                                        CvCheck.Extractability.class,
                                        Objects.requireNonNull(
                                                storedExtractability,
                                                () -> "A CV check by resume_matcher of " + file
                                                        + " has no extractability")),
                                storedIssues == null ? List.of() : storedIssues,
                                words));
            case KEYWORDS -> {
                if (storedExtractability != null || storedIssues != null && !storedIssues.isEmpty()) {
                    throw new IllegalStateException("A CV check by keywords of " + file
                            + " has what only a parse gives: extractability or parseIssues");
                }
                yield new CvCheck(checkedAt, new CvCheck.WordsOnly(file, words));
            }
            default -> throw new IllegalStateException("Unknown method of a CV check: " + method);
        };
    }
}
