package io.github.akolpako.jobscrawler.domain.company;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Compares company names the way postings write them: {@code Talwerk (Schweiz) AG}, {@code TALWERK Schweiz AG}
 * and {@code Talwerk} are one company.
 *
 * <p>Normalising a name lowers the case, drops accents, removes dots and apostrophes ({@code S.A.} becomes
 * {@code sa}), turns any other punctuation into a space and then drops legal {@code suffixes} from the end, one
 * after another. A suffix is normalised the same way, so {@code (Schweiz)} drops a trailing {@code schweiz}. A
 * name made only of suffixes keeps them.
 *
 * @param suffixes legal suffixes as written in the settings, for example {@code AG}, {@code GmbH}, {@code (Schweiz)}
 */
public record CompanyNames(List<String> suffixes) {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern JOINING = Pattern.compile("[.'’`´]");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");

    public CompanyNames {
        suffixes = List.copyOf(suffixes);
        for (String suffix : suffixes) {
            if (tokens(suffix).isEmpty()) {
                throw new InvalidValueException("Invalid company suffix: '" + suffix + "'");
            }
        }
    }

    private static final CompanyNames NO_SUFFIXES = new CompanyNames(List.of());

    /** A name normalised without dropping suffixes: the key that does not change with the settings. */
    public static String key(String name) {
        return NO_SUFFIXES.normalize(name);
    }

    /** Whether two names stand for the same company. */
    public boolean same(String first, String second) {
        return normalize(first).equals(normalize(second));
    }

    /** The comparable form of a name; blank for a name without letters or digits. */
    public String normalize(String name) {
        List<String> words = new ArrayList<>(tokens(name));
        boolean dropped = true;
        while (dropped) {
            dropped = false;
            for (String suffix : suffixes) {
                List<String> suffixWords = tokens(suffix);
                if (words.size() > suffixWords.size() && endsWith(words, suffixWords)) {
                    words.subList(words.size() - suffixWords.size(), words.size())
                            .clear();
                    dropped = true;
                }
            }
        }
        return String.join(" ", words);
    }

    private static boolean endsWith(List<String> words, List<String> tail) {
        return words.subList(words.size() - tail.size(), words.size()).equals(tail);
    }

    private static List<String> tokens(String value) {
        String plain =
                MARKS.matcher(Normalizer.normalize(value, Normalizer.Form.NFKD)).replaceAll("");
        String joined = JOINING.matcher(plain.toLowerCase(Locale.ROOT)).replaceAll("");
        return Arrays.stream(SEPARATORS.split(joined))
                .filter(word -> !word.isEmpty())
                .toList();
    }
}
