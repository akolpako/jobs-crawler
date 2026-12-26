package io.github.akolpako.jobscrawler.application.port.in.company;

import io.github.akolpako.jobscrawler.domain.company.Company.EmployerRating;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.SharedRefusal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A brief the agent wrote and what it found.
 *
 * @param text           plain text in short paragraphs and "- " lines, with no other markup (no bold, headings
 *                       or links in brackets); every fact with its source and date
 * @param redFlags       {@code null} to keep the stored red flags; otherwise they replace them, empty clears them
 * @param rating         {@code null} to keep the stored employer rating
 * @param interviewStyle {@code null} to keep the stored interview style
 * @param sources        the web pages the search of the brief used; empty from the agent
 */
public record BriefUpdate(
        Kind kind,
        String text,
        @Nullable List<RedFlag> redFlags,
        @Nullable EmployerRating rating,
        @Nullable InterviewStyle interviewStyle,
        List<WebPage> sources) {

    public BriefUpdate {
        Objects.requireNonNull(kind, "kind");
        if (text == null || text.isBlank()) {
            throw new InvalidValueException(SharedRefusal.BLANK.with("text"));
        }
        redFlags = redFlags == null ? null : List.copyOf(redFlags);
        sources = List.copyOf(sources);
    }

    public BriefUpdate(
            Kind kind,
            String text,
            @Nullable List<RedFlag> redFlags,
            @Nullable EmployerRating rating,
            @Nullable InterviewStyle interviewStyle) {
        this(kind, text, redFlags, rating, interviewStyle, List.of());
    }

    public BriefUpdate withSources(List<WebPage> pages) {
        return new BriefUpdate(kind, text, redFlags, rating, interviewStyle, pages);
    }

    /** Which of the company's briefs is written. */
    public enum Kind {
        /** Written by the rating step. */
        SHORT,
        /** Written while an application is prepared. */
        FULL
    }
}
