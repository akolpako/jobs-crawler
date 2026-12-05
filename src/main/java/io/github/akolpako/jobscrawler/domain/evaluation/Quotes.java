package io.github.akolpako.jobscrawler.domain.evaluation;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Checks that the filter's quote is really in the vacancy text. A model copies text loosely, so both sides are
 * normalised first: compatibility forms ({@code NFKC}), case, every kind of quotation mark and apostrophe, every kind
 * of hyphen and dash, soft hyphens and zero-width characters, and runs of whitespace including non-breaking spaces.
 */
public final class Quotes {

    private static final Pattern INVISIBLE = Pattern.compile("[\\u00AD\\u200B-\\u200D\\u2060\\uFEFF]");
    private static final Pattern QUOTE_MARKS = Pattern.compile("[\"'`´«»‹›‘’‚‛“”„‟]");
    private static final Pattern DASHES = Pattern.compile("[\\p{Pd}\\u2212]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");

    private Quotes() {}

    /** Whether {@code quote} occurs in {@code text} after normalisation; a blank quote is never found. */
    public static boolean foundIn(String quote, String text) {
        String needle = normalize(quote);
        return !needle.isEmpty() && normalize(text).contains(needle);
    }

    /** Whether two values are the same after normalisation; a blank value matches nothing. */
    public static boolean same(String given, String expected) {
        String normalized = normalize(given);
        return !normalized.isEmpty() && normalized.equals(normalize(expected));
    }

    private static String normalize(String value) {
        String compatible = Normalizer.normalize(value, Normalizer.Form.NFKC);
        String visible = INVISIBLE.matcher(compatible).replaceAll("");
        String quoted = QUOTE_MARKS.matcher(visible).replaceAll("\"");
        String dashed = DASHES.matcher(quoted).replaceAll("-");
        return WHITESPACE.matcher(dashed).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }
}
