package io.github.akolpako.jobscrawler.domain.cv;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Compares words of a vacancy with a CV the way a search would after a little care: case, ligatures and full-width
 * forms, dashes and slashes, and a dot inside a word do not matter, so {@code Node.js} finds {@code NodeJS} and
 * {@code CI/CD} finds {@code CI-CD}.
 */
public final class CvTerms {

    private static final Pattern SEPARATORS = Pattern.compile("[\\s\\-_/\\u2010-\\u2015]+");
    private static final Pattern INNER_DOT = Pattern.compile("(?<=[\\p{L}\\p{N}])\\.(?=[\\p{L}\\p{N}])");
    private static final String WORD_CHAR = "[\\p{L}\\p{N}+#]";

    private CvTerms() {}

    /** The form both sides are compared in. */
    public static String normalize(String text) {
        String folded = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        String spaced = SEPARATORS.matcher(folded).replaceAll(" ");
        return INNER_DOT.matcher(spaced).replaceAll("").strip();
    }

    /** Whether the normalized text holds the term as whole words. */
    public static boolean contains(String normalizedText, String term) {
        String normalizedTerm = normalize(term);
        if (normalizedTerm.isEmpty()) {
            return false;
        }
        return Pattern.compile("(?<!" + WORD_CHAR + ")" + Pattern.quote(normalizedTerm) + "(?!" + WORD_CHAR + ")")
                .matcher(normalizedText)
                .find();
    }
}
