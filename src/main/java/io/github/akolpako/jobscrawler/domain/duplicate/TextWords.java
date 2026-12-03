package io.github.akolpako.jobscrawler.domain.duplicate;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits a text into words the way duplicates are compared: letters and digits without case and accents, everything
 * else a boundary. Each character is normalized on its own, so a word keeps the span it has in the original text and
 * a page can mark it there: {@code Zürich} is {@code zurich} at the six characters of {@code Zürich}.
 */
public final class TextWords {

    private TextWords() {}

    public static List<Word> of(String text) {
        Plain plain = Plain.of(text);
        List<Word> words = new ArrayList<>();
        int length = plain.chars.length();
        int i = 0;
        while (i < length) {
            int start = i;
            while (i < length && isWordChar(plain.chars.codePointAt(i))) {
                i += Character.charCount(plain.chars.codePointAt(i));
            }
            if (i > start) {
                String key = plain.chars.substring(start, i).toLowerCase(Locale.ROOT);
                words.add(new Word(key, plain.origin.get(start), plain.originEnd.get(i - 1)));
            } else {
                i += Character.charCount(plain.chars.codePointAt(i));
            }
        }
        return words;
    }

    /** The keys of the words of {@code text}, in order. */
    public static List<String> keys(String text) {
        return of(text).stream().map(Word::key).toList();
    }

    private static boolean isWordChar(int c) {
        return switch (Character.getType(c)) {
            case Character.UPPERCASE_LETTER,
                    Character.LOWERCASE_LETTER,
                    Character.TITLECASE_LETTER,
                    Character.MODIFIER_LETTER,
                    Character.OTHER_LETTER,
                    Character.DECIMAL_DIGIT_NUMBER,
                    Character.LETTER_NUMBER,
                    Character.OTHER_NUMBER -> true;
            default -> false;
        };
    }

    private static boolean isMark(int c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    /** The text decomposed without marks, each character with the span of the original one it came from. */
    private record Plain(StringBuilder chars, List<Integer> origin, List<Integer> originEnd) {

        static Plain of(String text) {
            Plain plain = new Plain(new StringBuilder(text.length()), new ArrayList<>(), new ArrayList<>());
            for (int i = 0; i < text.length(); ) {
                int c = text.codePointAt(i);
                int next = i + Character.charCount(c);
                plain.add(Normalizer.normalize(Character.toString(c), Normalizer.Form.NFKD), i, next);
                i = next;
            }
            return plain;
        }

        private void add(String decomposed, int from, int to) {
            if (decomposed.codePoints().allMatch(TextWords::isMark)) {
                extendLast(to);
                return;
            }
            decomposed.codePoints().filter(c -> !isMark(c)).forEach(c -> {
                int before = chars.length();
                chars.appendCodePoint(c);
                for (int k = before; k < chars.length(); k++) {
                    origin.add(from);
                    originEnd.add(to);
                }
            });
        }

        /** A mark written apart belongs to the character before it. */
        private void extendLast(int to) {
            if (!originEnd.isEmpty()) {
                originEnd.set(originEnd.size() - 1, to);
            }
        }
    }
}
