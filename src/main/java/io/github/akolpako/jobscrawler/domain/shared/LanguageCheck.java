package io.github.akolpako.jobscrawler.domain.shared;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Whether a text the writer sends is clearly in another language than the user's. It is cautious, since a wrong
 * refusal loses a good text: a short or mixed text and one whose language cannot be told pass. What stands in quotes,
 * parentheses, links and block quotes is not counted: quotes, source titles and names keep their own language. Nor
 * are "not found" and "reviews not checked", which writers put into a brief as fixed English phrases.
 *
 * <p>Russian is told by its script. A text in Latin letters is told by its function words.
 */
public final class LanguageCheck {

    /** A text with fewer function words of another language than this passes. */
    private static final int MIN_HITS = 3;

    /** The other language must show this many times the function words the main one does. */
    private static final int TIMES_MAIN = 3;

    /** At least one word in this many must be a function word of the other language. */
    private static final int WORDS_PER_HIT = 10;

    /** Fewer Cyrillic words than this may be names; a Russian text has at least one word in three of them. */
    private static final int MIN_CYRILLIC_WORDS = 3;

    private static final int WORDS_PER_CYRILLIC = 3;

    /** A text for a Russian reader with fewer words than this passes even without any Cyrillic one. */
    private static final int MIN_LATIN_WORDS = 6;

    /** Below one Cyrillic word in this many a text is written in Latin letters. */
    private static final int WORDS_PER_STRAY_CYRILLIC = 10;

    private static final Pattern NOT_COUNTED = Pattern.compile(String.join(
            "|",
            "(?m:^\\s*>.*$)",
            "(?i:\\b(?:reviews not checked|not found)\\b)",
            "\\[[^\\]\\n]*]\\([^)\\n]*\\)",
            "https?://\\S+",
            "\\([^()\\n]*\\)",
            "[\"„“«»][^\"„“”«»\\n]*[\"“”«»]"));

    /** Words that the lists of two languages would take for their own, or that are frequent in another one. */
    private static final Set<String> AMBIGUOUS = Set.of("an", "au", "des", "du", "e", "in", "per");

    private static final Map<String, Set<String>> MORE = Map.of(
            "en",
                    Set.of(
                            "are", "but", "or", "this", "that", "it", "its", "be", "has", "have", "no", "not", "which",
                            "their", "more"),
            "de",
                    Set.of(
                            "eine", "einen", "einem", "einer", "dem", "nicht", "kein", "keine", "sind", "oder", "aber",
                            "auch", "als", "nach", "über", "aus", "zum", "zur", "sich", "wird", "werden", "ohne",
                            "wegen", "sehr", "nur", "vom", "beim", "sowie", "es", "noch", "mehr"));

    private static final Map<String, Set<String>> WORDS = FunctionWords.BY_LANGUAGE.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, LanguageCheck::distinctive));

    private LanguageCheck() {}

    public static boolean isClearlyNotIn(String text, MainLanguage language) {
        List<String> words = FunctionWords.words(NOT_COUNTED.matcher(text).replaceAll(" "));
        long cyrillic = words.stream().filter(LanguageCheck::isCyrillic).count();
        if (cyrillic >= MIN_CYRILLIC_WORDS && cyrillic * WORDS_PER_CYRILLIC >= words.size()) {
            return language != MainLanguage.RU;
        }
        if (language == MainLanguage.RU) {
            return words.size() >= MIN_LATIN_WORDS && cyrillic * WORDS_PER_STRAY_CYRILLIC < words.size();
        }
        long main = FunctionWords.hits(words, Objects.requireNonNull(WORDS.get(language.key())));
        return WORDS.entrySet().stream()
                .filter(entry -> !entry.getKey().equals(language.key()))
                .mapToLong(entry -> FunctionWords.hits(words, entry.getValue()))
                .anyMatch(
                        hits -> hits >= MIN_HITS && hits >= TIMES_MAIN * main && hits * WORDS_PER_HIT >= words.size());
    }

    private static boolean isCyrillic(String word) {
        return Character.UnicodeScript.of(word.codePointAt(0)) == Character.UnicodeScript.CYRILLIC;
    }

    private static Set<String> distinctive(Map.Entry<String, Set<String>> language) {
        Set<String> words = new HashSet<>(language.getValue());
        words.addAll(MORE.getOrDefault(language.getKey(), Set.of()));
        words.removeAll(AMBIGUOUS);
        return Set.copyOf(words);
    }
}
