package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * The last check of a CV file of a preparation: what a parser reads of it and which words of the vacancy it lacks.
 * There is no score: a number of the words found leads to fitting the CV to the words instead of to the work.
 *
 * @param checkedAt when the server took the check; the agent's clock is not trusted
 */
public record CvCheck(Instant checkedAt, Result result) {

    public static final int MAX_GAPS = 30;
    public static final int MAX_GAP_LENGTH = 40;
    public static final int MAX_PARSE_ISSUES = 10;
    public static final int MAX_PARSE_ISSUE_LENGTH = 120;

    public CvCheck {
        Objects.requireNonNull(checkedAt, "checkedAt");
        Objects.requireNonNull(result, "result");
    }

    /** The full path of the checked file. */
    public String file() {
        return result.file();
    }

    /** What the agent found, by the way it checked. */
    public sealed interface Result {

        /** The full path of the checked file: a {@code cv} file of the preparation. */
        String file();

        /** Words of the vacancy the CV as built does not use; without repeats, case ignored. */
        List<String> gaps();
    }

    /**
     * Resume-Matcher parsed the file.
     *
     * @param parseIssues what the parser lost, in the agent's words
     */
    public record Parsed(String file, Extractability extractability, List<String> parseIssues, List<String> gaps)
            implements Result {

        public Parsed {
            file = requireFile(file);
            Objects.requireNonNull(extractability, "extractability");
            parseIssues = lines(parseIssues, "parseIssues", MAX_PARSE_ISSUES, MAX_PARSE_ISSUE_LENGTH);
            gaps = distinctGaps(gaps);
        }
    }

    /** The skill compared the words of the vacancy with the text of the CV only; nothing parsed the file. */
    public record WordsOnly(String file, List<String> gaps) implements Result {

        public WordsOnly {
            file = requireFile(file);
            gaps = distinctGaps(gaps);
        }
    }

    /** How much text a parser gets from the file, as Resume-Matcher says it. */
    public enum Extractability {
        FULL,
        PARTIAL,
        NONE
    }

    // Not stripped: FileRef keeps its path as given, and the check must match it.
    private static String requireFile(String file) {
        return Texts.requireNonBlank(file, "cvCheck.file");
    }

    private static List<String> distinctGaps(List<String> gaps) {
        Set<String> seen = new HashSet<>();
        List<String> kept = new ArrayList<>();
        for (String gap : lines(gaps, "gaps", Integer.MAX_VALUE, MAX_GAP_LENGTH)) {
            if (seen.add(gap.toLowerCase(Locale.ROOT))) {
                kept.add(gap);
            }
        }
        if (kept.size() > MAX_GAPS) {
            throw new InvalidValueException("cvCheck.gaps holds " + kept.size() + " words, at most " + MAX_GAPS);
        }
        return List.copyOf(kept);
    }

    private static List<String> lines(List<String> given, String name, int maxCount, int maxLength) {
        Objects.requireNonNull(given, name);
        if (given.size() > maxCount) {
            throw new InvalidValueException(
                    "cvCheck." + name + " holds " + given.size() + " lines, at most " + maxCount);
        }
        List<String> stripped = new ArrayList<>(given.size());
        for (String line : given) {
            String text =
                    Texts.requireNonBlank(line, "cvCheck." + name + " entry").strip();
            if (text.length() > maxLength) {
                throw new InvalidValueException(
                        "cvCheck." + name + " entry '" + text + "' is longer than " + maxLength + " characters");
            }
            stripped.add(text);
        }
        return List.copyOf(stripped);
    }
}
