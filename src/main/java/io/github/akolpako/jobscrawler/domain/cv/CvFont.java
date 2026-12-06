package io.github.akolpako.jobscrawler.domain.cv;

import java.util.Objects;

/**
 * A font the file uses.
 *
 * @param embedded whether the file carries the font; a font that is not embedded is drawn with whatever the reader
 *     has, and its letters may not map to text
 */
public record CvFont(String name, boolean embedded) {

    public CvFont {
        Objects.requireNonNull(name, "name");
    }
}
