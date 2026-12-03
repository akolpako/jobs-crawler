package io.github.akolpako.jobscrawler.application.port.out.collect;

import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A posting's plain text and the facts that come only with it, as a site answers a request for the text.
 *
 * @param attrs   {@link Attrs#NONE} when the site gives its facts with the search card or not at all
 * @param logoUrl the employer's logo the posting shows; {@code null} when it shows none
 */
public record PostingText(
        String text, Attrs attrs, @Nullable String logoUrl) {

    public PostingText {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(attrs, "attrs");
        logoUrl = logoUrl == null || logoUrl.isBlank() ? null : logoUrl.strip();
    }

    /** A text without a logo. */
    public PostingText(String text, Attrs attrs) {
        this(text, attrs, null);
    }

    /** A text without facts of its own. */
    public static PostingText of(String text) {
        return new PostingText(text, Attrs.NONE);
    }
}
