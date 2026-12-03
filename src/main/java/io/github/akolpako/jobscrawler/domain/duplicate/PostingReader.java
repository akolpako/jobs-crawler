package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.place.PlaceSide;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Reads a vacancy for the check for duplicates with the words of one installation ({@link DuplicateWords}).
 *
 * <p>A title loses what sites dress it with and keeps the rest, words in brackets too: {@code Engineer (Senior)}
 * and {@code Engineer (Junior)} differ. Gender marks follow a rule that knows no language: single letters joined by
 * {@code /} ({@code m/w/d}, {@code h/f}), one letter in brackets ({@code (a)}) and {@code all genders}; workloads
 * like {@code 80-100%} go too.
 *
 * <p>A reference number is a label of the settings followed by a value with a digit: {@code Job ID: 12345},
 * {@code Referenznummer AB-1234}.
 */
public final class PostingReader {

    private static final Pattern WORKLOAD = Pattern.compile("\\d+\\s*%?\\s*[-–]\\s*\\d+\\s*%|\\d+\\s*%");
    private static final Pattern LETTERS_BY_SLASH =
            Pattern.compile("(?<![\\p{L}\\p{N}])\\p{L}(?:\\s*/\\s*\\p{L})+(?![\\p{L}\\p{N}+#])");
    private static final Pattern LETTER_IN_BRACKETS = Pattern.compile("\\(\\s*\\p{L}\\s*\\)");
    private static final Pattern ALL_GENDERS =
            Pattern.compile("(?<![\\p{L}\\p{N}])all\\s+genders?(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE);
    private static final String VALUE = "[\\s:#.\\-–]*([\\p{L}\\p{N}][\\p{L}\\p{N}_./\\-]*)";
    private static final Pattern NOT_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern DIGIT = Pattern.compile("\\p{N}");

    private final Set<String> levelWords;
    private final @Nullable Pattern reference;

    public PostingReader(DuplicateWords words) {
        this.levelWords = words.levelWords().stream()
                .map(word -> TextWords.keys(word).getFirst())
                .collect(Collectors.toUnmodifiableSet());
        this.reference = words.referenceLabels().isEmpty()
                ? null
                : Pattern.compile(
                        "(?<![\\p{L}\\p{N}])(?:"
                                + words.referenceLabels().stream()
                                        .sorted(Comparator.comparingInt(String::length)
                                                .reversed())
                                        .map(PostingReader::label)
                                        .collect(Collectors.joining("|"))
                                + ")" + VALUE,
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public Posting read(String role, String text, PlaceSide place) {
        Set<String> title = titleWords(role);
        Set<String> levels = title.stream().filter(levelWords::contains).collect(Collectors.toUnmodifiableSet());
        return new Posting(title, levels, ComparedText.of(text), references(text), place);
    }

    static Set<String> titleWords(String role) {
        String bare = WORKLOAD.matcher(role).replaceAll(" ");
        bare = LETTERS_BY_SLASH.matcher(bare).replaceAll(" ");
        bare = LETTER_IN_BRACKETS.matcher(bare).replaceAll(" ");
        bare = ALL_GENDERS.matcher(bare).replaceAll(" ");
        return new LinkedHashSet<>(TextWords.keys(bare));
    }

    /** No labels, no numbers: a value with a digit alone is not a reference number. */
    private Set<String> references(String text) {
        Set<String> numbers = new LinkedHashSet<>();
        Pattern labelled = reference;
        if (labelled == null) {
            return numbers;
        }
        Matcher matcher = labelled.matcher(text);
        while (matcher.find()) {
            String value =
                    NOT_LETTER_OR_DIGIT.matcher(matcher.group(1)).replaceAll("").toUpperCase(Locale.ROOT);
            if (DIGIT.matcher(value).find()) {
                numbers.add(value);
            }
        }
        return numbers;
    }

    /** A label that ends in a letter or digit does not match the start of a longer word. */
    private static String label(String label) {
        String quoted = Pattern.quote(label);
        int last = label.codePointBefore(label.length());
        return Character.isLetterOrDigit(last) ? quoted + "(?![\\p{L}\\p{N}])" : quoted;
    }
}
