package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The lines our source adapters append to a posting's text, {@code Seniority level: Mid-Senior level} from the
 * criteria of LinkedIn or {@code Experience level: Senior} from swissdevjobs. They are our noise, not the
 * employer's text, so duplicates are compared without them; the stored text keeps them.
 */
public final class PostingFacts {

    public static final String SENIORITY_LEVEL = "Seniority level";
    public static final String EMPLOYMENT_TYPE = "Employment type";
    public static final String INDUSTRIES = "Industries";
    public static final String JOB_FUNCTION = "Job function";
    public static final String EXPERIENCE_LEVEL = "Experience level";

    /** Every label an adapter writes before the colon of its line. */
    public static final List<String> LABELS =
            List.of(SENIORITY_LEVEL, EMPLOYMENT_TYPE, INDUSTRIES, JOB_FUNCTION, EXPERIENCE_LEVEL);

    private static final Pattern LINE = Pattern.compile(
            "^[ \\t]*(?:"
                    + LABELS.stream()
                            .sorted(Comparator.comparingInt(String::length).reversed())
                            .map(Pattern::quote)
                            .collect(Collectors.joining("|"))
                    + ")[ \\t]*:[^\\n]*$",
            Pattern.MULTILINE | Pattern.CASE_INSENSITIVE);

    private PostingFacts() {}

    /** The lines of {@code text} that an adapter appended, in order. */
    static List<Line> lines(String text) {
        return LINE.matcher(text)
                .results()
                .map(match -> new Line(match.start(), match.end()))
                .toList();
    }

    /** The span of one appended line in the text. */
    record Line(int start, int end) {

        boolean holds(int index) {
            return index >= start && index < end;
        }
    }
}
