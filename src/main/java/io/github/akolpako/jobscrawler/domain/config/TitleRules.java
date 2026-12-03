package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Filters vacancies by title before their text is downloaded.
 *
 * <p>A title passes when it contains a {@code pass} word and no {@code fail} word;
 * an {@code overrides} word in the title cancels the fail words. Case is ignored and runs of
 * whitespace count as one space.
 *
 * <ul>
 *   <li>{@code pass} words match as part of a word: {@code entwickler} matches {@code Softwareentwickler}.</li>
 *   <li>{@code fail} and {@code overrides} words match as whole words: the neighbouring characters must not be
 *       letters or digits. {@code intern} does not match {@code International}; {@code java} does not match
 *       {@code JavaScript}. The check is skipped on an edge where the word itself ends in punctuation, so
 *       {@code .net} matches {@code ASP.NET} and {@code c++} matches {@code C++/Java}.</li>
 *   <li>A trailing {@code *} makes a word a prefix: {@code praktik*} matches {@code Praktikum} and
 *       {@code Praktikant}.</li>
 * </ul>
 *
 * <p>The words are kept as written; matching normalises them.
 */
public record TitleRules(List<String> pass, List<String> fail, List<String> overrides) {

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00A0]+");
    private static final String PREFIX_MARK = "*";

    public TitleRules {
        pass = validated(pass, "pass");
        fail = validated(fail, "fail");
        overrides = validated(overrides, "overrides");
    }

    public static TitleRules empty() {
        return new TitleRules(List.of(), List.of(), List.of());
    }

    public boolean passes(String title) {
        return check(title).passed();
    }

    /**
     * Whether a title rejected for {@code rejectedFor} is judged otherwise now: it passes, or another fail word
     * rejects it.
     *
     * @param rejectedFor the fail word stored with the rejection; {@code null} for a rejection stored without one
     */
    public boolean outdated(String title, @Nullable String rejectedFor) {
        TitleVerdict verdict = check(title);
        return verdict.passed() || !Objects.equals(verdict.failWord(), rejectedFor);
    }

    public TitleVerdict check(String title) {
        String text = normalize(title);
        return new TitleVerdict(
                matches(pass, text, TitleRules::containsPart),
                matches(fail, text, TitleRules::containsWord),
                matches(overrides, text, TitleRules::containsWord));
    }

    private static List<String> matches(List<String> words, String text, BiPredicate<String, String> matcher) {
        return words.stream()
                .filter(word -> matcher.test(text, normalize(word)))
                .toList();
    }

    private static boolean containsPart(String text, String word) {
        return text.contains(stripPrefixMark(word));
    }

    private static boolean containsWord(String text, String word) {
        boolean prefix = word.endsWith(PREFIX_MARK);
        String body = stripPrefixMark(word);
        boolean checkLeft = isWordChar(body.codePointAt(0));
        boolean checkRight = !prefix && isWordChar(body.codePointBefore(body.length()));
        for (int start = text.indexOf(body); start >= 0; start = text.indexOf(body, start + 1)) {
            int end = start + body.length();
            boolean leftFree = !checkLeft || start == 0 || !isWordChar(text.codePointBefore(start));
            boolean rightFree = !checkRight || end == text.length() || !isWordChar(text.codePointAt(end));
            if (leftFree && rightFree) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWordChar(int codePoint) {
        return Character.isLetterOrDigit(codePoint);
    }

    private static String stripPrefixMark(String word) {
        return word.endsWith(PREFIX_MARK) ? word.substring(0, word.length() - PREFIX_MARK.length()) : word;
    }

    /** A word as matching reads it: two words of one normalised form match the same titles. */
    public static String normalized(String word) {
        return normalize(word);
    }

    private static String normalize(String value) {
        return WHITESPACE.matcher(value).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }

    private static List<String> validated(List<String> words, String list) {
        List<String> copy = List.copyOf(words);
        for (String word : copy) {
            String body = stripPrefixMark(normalize(word));
            if (body.isEmpty() || body.contains(PREFIX_MARK)) {
                throw new InvalidValueException("Invalid word in " + list + ": '" + word
                        + "'. Words must not be blank; '*' is allowed only at the end.");
            }
        }
        return copy;
    }
}
