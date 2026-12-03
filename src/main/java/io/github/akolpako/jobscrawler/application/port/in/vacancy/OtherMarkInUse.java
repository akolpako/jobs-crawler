package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import java.util.Objects;

/**
 * A text the agent gave the {@code other} mark lately, with how often: a text that keeps coming back is a hard rule
 * the criteria miss.
 *
 * @param text   the text as the agent wrote it the last time; texts that differ only in case and spaces count as one
 * @param recent vacancies evaluated in the last 30 days that carry it
 */
public record OtherMarkInUse(String text, int recent) {

    public OtherMarkInUse {
        Objects.requireNonNull(text, "text");
        if (recent < 1) {
            throw new IllegalArgumentException("recent must be positive");
        }
    }
}
