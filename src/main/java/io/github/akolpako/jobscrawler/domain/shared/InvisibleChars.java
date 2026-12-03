package io.github.akolpako.jobscrawler.domain.shared;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Characters a reader of a page does not see but a model reading the text does: they can hide an instruction or split a
 * word ({@code Ja​va}) so that title rules and company names no longer match.
 */
public final class InvisibleChars {

    /**
     * Control characters other than whitespace ({@code \t \n \u000B \f \r}), soft hyphen, zero-width characters and
     * invisible operators, bidi marks and controls, BOM, variation selectors and Unicode tags.
     */
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cc}&&[^\\t\\n\\x0B\\f\\r]]"
            + "|[\\u00AD\\u061C\\u180E\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\u2066-\\u2069\\uFEFF]"
            + "|[\\uFE00-\\uFE0F\\x{E0100}-\\x{E01EF}\\x{E0000}-\\x{E007F}]");

    private InvisibleChars() {}

    /** The value without invisible characters. */
    public static String remove(String value) {
        return INVISIBLE.matcher(value).replaceAll("");
    }

    /** The value without invisible characters, stripped; {@code null} when nothing visible is left or it is {@code null}. */
    public static @Nullable String removeToNull(@Nullable String value) {
        return value == null ? null : Texts.blankToNull(remove(value));
    }
}
