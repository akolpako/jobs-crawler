package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The check of a CV file, flat; no score.
 *
 * @param method         {@code resume_matcher} or {@code keywords}
 * @param extractability {@code full}, {@code partial} or {@code none}; {@code null} with {@code keywords}
 * @param parseIssues    empty with {@code keywords}
 */
record CvCheckBody(
        @KeysOf(values = {"resume_matcher", "keywords"}) String method,
        String file,
        Instant checkedAt,
        @KeysOf(CvCheck.Extractability.class) @Nullable String extractability,
        List<String> parseIssues,
        List<String> gaps) {

    static CvCheckBody from(CvCheck check) {
        return switch (check.result()) {
            case CvCheck.Parsed parsed ->
                new CvCheckBody(
                        "resume_matcher",
                        parsed.file(),
                        check.checkedAt(),
                        ApiKeys.of(parsed.extractability()),
                        parsed.parseIssues(),
                        parsed.gaps());
            case CvCheck.WordsOnly words ->
                new CvCheckBody("keywords", words.file(), check.checkedAt(), null, List.of(), words.gaps());
        };
    }
}
