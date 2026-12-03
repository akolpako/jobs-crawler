package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The title and city that a check by one key and {@link TextSimilarity Jaccard} compared; the calibration of
 * {@link DuplicateRules} reads them to show what that check would say. The title leaves out what is in brackets,
 * workload percentages and gender marks: {@code Java Engineer (m/w/d) 80-100%} and {@code Java Engineer} are one
 * title. The city is the part before the first comma without postal codes: {@code 8005 Zürich} and
 * {@code Zurich, Zurich, Switzerland} are one city.
 */
public final class DuplicateKey {

    private static final Pattern BRACKETS = Pattern.compile("\\([^)]*\\)|\\[[^]]*]");
    private static final Pattern WORKLOAD = Pattern.compile("\\d+\\s*%?\\s*[-–]\\s*\\d+\\s*%|\\d+\\s*%");
    private static final Pattern GENDER = Pattern.compile("(?i)\\b[mwfdx]\\s*/\\s*[mwfdx](\\s*/\\s*[mwfdx])?\\b");
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private DuplicateKey() {}

    /** The title's words without case and accents. */
    static String title(String role) {
        String bare = BRACKETS.matcher(role).replaceAll(" ");
        bare = WORKLOAD.matcher(bare).replaceAll(" ");
        bare = GENDER.matcher(bare).replaceAll(" ");
        return String.join(" ", TextSimilarity.words(bare));
    }

    /** The city's words without case and accents; empty when the posting gives none. */
    static String city(@Nullable String city) {
        if (city == null) {
            return "";
        }
        String first = city.split(",", 2)[0];
        return String.join(" ", TextSimilarity.words(DIGITS.matcher(first).replaceAll(" ")));
    }
}
