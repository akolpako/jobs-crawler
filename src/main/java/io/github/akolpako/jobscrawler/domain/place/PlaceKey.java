package io.github.akolpako.jobscrawler.domain.place;

import java.lang.Character.UnicodeScript;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The key of a place's spelling, the same for any language: {@code Zürich}, {@code Zurich}, {@code ZÜRICH} and
 * {@code 8005 Zürich} give {@code zurich}. Accents come off Latin letters only: in Devanagari or Arabic the signs
 * tell names apart. Case is folded fully ({@code ß} gives {@code ss}); digits and punctuation become spaces. Nothing
 * else is guessed: a word like {@code Area} or {@code Stadt} stays, and a spelling naming several places is one key.
 */
public final class PlaceKey {

    private static final Pattern SPACES = Pattern.compile(" +");
    private static final Pattern FIRST_PART_END = Pattern.compile("[,;]");

    private PlaceKey() {}

    /** The key of {@code raw}; empty when it is {@code null} or has no letter. */
    public static Optional<String> of(@Nullable String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String key = clean(clean(raw).toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT));
        return key.isEmpty() ? Optional.empty() : Optional.of(key);
    }

    /**
     * The key of the spelling up to its first comma or semicolon: {@code zurich} for
     * {@code Zurich, Zurich, Switzerland}. Unrecognised spellings are compared by it too.
     *
     * @return empty when that part has no letter
     */
    public static Optional<String> firstOf(@Nullable String raw) {
        return raw == null ? Optional.empty() : of(FIRST_PART_END.split(raw, 2)[0]);
    }

    private static String clean(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD);
        StringBuilder key = new StringBuilder(decomposed.length());
        Base base = Base.NONE;
        for (int i = 0; i < decomposed.length(); ) {
            int c = decomposed.codePointAt(i);
            i += Character.charCount(c);
            if (isMark(c)) {
                if (base == Base.OTHER) {
                    key.appendCodePoint(c);
                }
            } else if (Character.isLetter(c)) {
                base = UnicodeScript.of(c) == UnicodeScript.LATIN ? Base.LATIN : Base.OTHER;
                key.appendCodePoint(c);
            } else {
                base = Base.NONE;
                key.append(' ');
            }
        }
        return SPACES.matcher(key).replaceAll(" ").strip();
    }

    private static boolean isMark(int c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    /** The letter a combining mark belongs to. */
    private enum Base {
        NONE,
        LATIN,
        OTHER
    }
}
