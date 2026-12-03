package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * How the UI shows a source: its name, and the letter and colour of its badge on the picture of the Collect stage
 *. The source adapter declares it.
 *
 * @param letter one character
 * @param color  CSS hex colour, {@code #rrggbb}
 */
public record SourceBadge(String name, String letter, String color) {

    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

    public SourceBadge {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(letter, "letter");
        Objects.requireNonNull(color, "color");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (letter.codePointCount(0, letter.length()) != 1 || letter.isBlank()) {
            throw new IllegalArgumentException("letter must be one character, not '" + letter + "'");
        }
        if (!HEX.matcher(color).matches()) {
            throw new IllegalArgumentException("color must be #rrggbb, not '" + color + "'");
        }
    }
}
