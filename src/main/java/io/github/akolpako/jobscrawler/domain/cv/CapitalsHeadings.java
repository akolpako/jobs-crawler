package io.github.akolpako.jobscrawler.domain.cv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Tells an abbreviation from a word of a heading set in capitals, which has the same shape, by where it stands: a
 * heading stands by itself, alone on its line, before a colon, a dash or a question mark, or at the start of a
 * sentence. A word of capitals is an abbreviation when at least one of its places is not a heading, so one that
 * stands only in headings is left out.
 */
final class CapitalsHeadings {

    /** A heading holds a word this long; a shorter one may as well be an abbreviation. */
    private static final int LONG_WORD = 5;

    /** A single word that the text of the section follows directly, with neither colon nor line break. */
    private static final int RUN_IN_WORD = 6;

    /** Words of capitals joined by spaces that make a heading even in the middle of a sentence. */
    private static final int LONG_PHRASE = 3;

    private static final Pattern BULLET = unicode("\\s*[-–—*•·▪◦‣]\\s+");
    private static final Pattern JOINER = unicode("[\\s\\p{N}\\p{Pd}&+*_#'’()]*");
    private static final Pattern SPACED = unicode("[\\s\\p{N}*_#'’]*");
    private static final Pattern SENTENCE_START = unicode("(?:.*[.!?…])?[^\\p{L}]*");
    private static final Pattern LIST_GOES_ON = unicode("[\\s*_]*[,;/|]");
    private static final Pattern LABEL = unicode("[\\s*_]*(?:[:?!]|\\p{Pd}\\s)");
    private static final Pattern RUN_IN = unicode("[*_]*\\s[\\s*_]*\\p{Lu}\\p{Ll}");

    private CapitalsHeadings() {}

    /** The words of capitals that stand somewhere as no heading does, each in the form terms are compared in. */
    static Set<String> abbreviations(String text) {
        Set<String> ordinary = ordinaryWords(text);
        return Arrays.stream(text.split("\\R"))
                .flatMap(line -> abbreviationsOf(line, ordinary))
                .map(CvTerms::normalize)
                .collect(Collectors.toSet());
    }

    /** The words of a list item are the content of a section, never its heading. */
    private static Stream<String> abbreviationsOf(String line, Set<String> ordinary) {
        Stream<Phrase> phrases = phrases(line).stream();
        if (BULLET.matcher(line).lookingAt()) {
            return phrases.flatMap(phrase -> phrase.words().stream());
        }
        return phrases.flatMap(phrase -> {
            Place place = Place.of(line, phrase);
            if (place.isHeading(phrase)) {
                return Stream.empty();
            }
            return phrase.words().stream().filter(word -> !place.standsByItself() || !ordinary.contains(lower(word)));
        });
    }

    /** The words the text writes in normal case somewhere. */
    private static Set<String> ordinaryWords(String text) {
        Set<String> words = new HashSet<>();
        Matcher tokens = ShapeKeywords.TOKEN.matcher(text);
        while (tokens.find()) {
            String token = ShapeKeywords.trimTrailingDots(tokens.group());
            if (!isCapitals(token)) {
                words.add(lower(token));
            }
        }
        return words;
    }

    /** The runs of words of capitals of one line. */
    private static List<Phrase> phrases(String line) {
        List<Phrase> phrases = new ArrayList<>();
        Phrase open = null;
        Matcher tokens = ShapeKeywords.TOKEN.matcher(line);
        while (tokens.find()) {
            String token = ShapeKeywords.trimTrailingDots(tokens.group());
            if (token.chars().noneMatch(Character::isLetter)) {
                continue;
            }
            boolean capitals = isCapitals(token);
            if (open != null
                    && capitals
                    && JOINER.matcher(gap(line, open, tokens)).matches()) {
                open = open.with(token, tokens.start(), gap(line, open, tokens));
                continue;
            }
            if (open != null) {
                phrases.add(open);
            }
            open = capitals ? Phrase.at(token, tokens.start()) : null;
        }
        if (open != null) {
            phrases.add(open);
        }
        return phrases;
    }

    private static String gap(String line, Phrase before, Matcher next) {
        return line.substring(before.end(), next.start());
    }

    private static boolean isCapitals(String token) {
        return token.chars().anyMatch(Character::isUpperCase)
                && token.chars().filter(Character::isLetter).allMatch(c -> Character.isUpperCase(c) || c == 'ß');
    }

    private static long letters(String word) {
        return word.chars().filter(Character::isLetter).count();
    }

    private static String lower(String word) {
        return word.toLowerCase(Locale.ROOT);
    }

    private static Pattern unicode(String regex) {
        return Pattern.compile(regex, Pattern.UNICODE_CHARACTER_CLASS);
    }

    /**
     * Words of capitals in a row. {@code words} leaves out single letters ({@code À PROPOS}), which tell nothing;
     * {@code spaced} is false when a dash, an ampersand or a bracket joins them, as they also join abbreviations.
     */
    private record Phrase(List<String> words, int start, int end, boolean spaced) {

        static Phrase at(String token, int start) {
            return new Phrase(List.of(), start, start, true).with(token, start, "");
        }

        Phrase with(String token, int at, String gap) {
            List<String> longer = new ArrayList<>(words);
            if (letters(token) > 1) {
                longer.add(token);
            }
            boolean stillSpaced = spaced && SPACED.matcher(gap).matches();
            return new Phrase(List.copyOf(longer), start, at + token.length(), stillSpaced);
        }
    }

    /**
     * How a phrase stands on its line: {@code alone} with no other word, a {@code label} before a colon, a dash,
     * {@code ?} or {@code !}, {@code opens} a sentence that does not go on as a list, {@code runIn} with the text of
     * its section.
     */
    private record Place(boolean alone, boolean label, boolean opens, boolean runIn) {

        static Place of(String line, Phrase phrase) {
            String before = line.substring(0, phrase.start());
            String after = line.substring(phrase.end());
            boolean alone = before.chars().noneMatch(Character::isLetter)
                    && after.chars().noneMatch(Character::isLetter);
            boolean opens = SENTENCE_START.matcher(before).matches()
                    && !LIST_GOES_ON.matcher(after).lookingAt();
            return new Place(
                    alone,
                    opens && LABEL.matcher(after).lookingAt(),
                    opens,
                    opens && RUN_IN.matcher(after).lookingAt());
        }

        boolean standsByItself() {
            return alone || label;
        }

        boolean isHeading(Phrase phrase) {
            List<String> words = phrase.words();
            boolean isLong = words.stream().anyMatch(word -> letters(word) >= LONG_WORD);
            if (words.size() == 1) {
                return isLong && standsByItself() || runIn && letters(words.getFirst()) >= RUN_IN_WORD;
            }
            boolean longPhrase = words.size() >= LONG_PHRASE && phrase.spaced();
            return alone && phrase.spaced() || isLong && (alone || opens || longPhrase);
        }
    }
}
