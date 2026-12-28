package io.github.akolpako.jobscrawler.domain.company;

import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * An employer. The server creates it from the first card with a new name; the user adds aliases, blocks, watches
 * and targets it; the rating agent writes the brief and what the brief found.
 *
 * @param id             {@code null} until the company is saved
 * @param aliases        other names of the same company, used to recognise it on other sites
 * @param blocked        {@code null} unless the user blocked the company; its vacancies are then filtered out
 *                       before their text is downloaded
 * @param watched        the company is on the watch list: its vacancies are rated as any other and show in the
 *                       watch list of the review instead of their bands
 * @param target         {@code null} unless the company is on the user's list of targets
 * @param redFlags       layoffs, losses or restructuring the brief found
 * @param rating         {@code null} until a brief found an employer rating
 * @param reapplyAfter   {@code null} when nothing holds back a new application; otherwise the date before which the
 *                       user should not apply again
 * @param logo           whether the server holds a logo of the company and what was tried
 * @param version        the optimistic lock version of the stored company; {@code null} until it is saved
 */
public record Company(
        @Nullable String id,
        String name,
        List<String> aliases,
        @Nullable Block blocked,
        boolean watched,
        @Nullable Target target,
        InterviewStyle interviewStyle,
        List<RedFlag> redFlags,
        @Nullable EmployerRating rating,
        Briefs brief,
        @Nullable LocalDate reapplyAfter,
        CompanyLogo logo,
        @Nullable Long version) {

    /** A red flag counts against the company while it is younger than this. */
    public static final int RED_FLAG_MONTHS = 12;

    public Company {
        Texts.requireNonBlank(name, "name");
        aliases = List.copyOf(aliases);
        aliases.forEach(alias -> Texts.requireNonBlank(alias, "alias"));
        Objects.requireNonNull(interviewStyle, "interviewStyle");
        redFlags = List.copyOf(redFlags);
        Objects.requireNonNull(brief, "brief");
        Objects.requireNonNull(logo, "logo");
    }

    /** A company the server has just met in a card: nothing known about it yet. */
    public static Company named(String name) {
        return new Company(
                null,
                name,
                List.of(),
                null,
                false,
                null,
                InterviewStyle.UNKNOWN,
                List.of(),
                null,
                Briefs.NONE,
                null,
                CompanyLogo.NONE,
                null);
    }

    /**
     * The name as the unique key of the store: normalised like {@link CompanyNames} but without dropping
     * suffixes, which are configurable. It keeps two instances from creating one company twice.
     */
    public String nameKey() {
        return CompanyNames.key(name);
    }

    /** This company as stored under {@code id} with {@code version}. */
    public Company stored(String id, long version) {
        return new Company(
                id,
                name,
                aliases,
                blocked,
                watched,
                target,
                interviewStyle,
                redFlags,
                rating,
                brief,
                reapplyAfter,
                logo,
                version);
    }

    /**
     * This company as a {@code config} archive carries it: without the id and the version of the store,
     * which a load assigns anew, and without briefs and logo, which belong to a {@code full} archive.
     */
    public Company asConfig() {
        return new Company(
                null,
                name,
                aliases,
                blocked,
                watched,
                target,
                interviewStyle,
                redFlags,
                rating,
                Briefs.NONE,
                reapplyAfter,
                CompanyLogo.NONE,
                null);
    }

    /** This company with what a brief found; the user's fields stay. */
    public Company withFindings(
            Briefs brief, List<RedFlag> redFlags, @Nullable EmployerRating rating, InterviewStyle interviewStyle) {
        return new Company(
                id,
                name,
                aliases,
                blocked,
                watched,
                target,
                interviewStyle,
                redFlags,
                rating,
                brief,
                reapplyAfter,
                logo,
                version);
    }

    /** This company with what is known of its logo now. */
    public Company withLogo(CompanyLogo logo) {
        return new Company(
                id,
                name,
                aliases,
                blocked,
                watched,
                target,
                interviewStyle,
                redFlags,
                rating,
                brief,
                reapplyAfter,
                logo,
                version);
    }

    /** @param date {@code null} when nothing holds back a new application */
    public Company withReapplyAfter(@Nullable LocalDate date) {
        return new Company(
                id,
                name,
                aliases,
                blocked,
                watched,
                target,
                interviewStyle,
                redFlags,
                rating,
                brief,
                date,
                logo,
                version);
    }

    /**
     * This company with what the user changes in it: the name, aliases, block, watch and target. What the agent
     * found stays. A new name keeps the old one as an alias, so the next card with it still finds this company; an
     * alias equal to the new name is dropped.
     *
     * @param version the version the user read, which the write is checked against
     */
    public Company withUserFields(CompanyEdit edit, @Nullable Long version) {
        return new Company(
                id,
                edit.name(),
                aliasesBeside(edit.name(), Stream.concat(edit.aliases().stream(), Stream.of(name))),
                edit.blocked(),
                edit.watched(),
                edit.target(),
                interviewStyle,
                redFlags,
                rating,
                brief,
                reapplyAfter,
                logo,
                version);
    }

    /**
     * This company with {@code other}, a second record of the same company, merged in: the other's name
     * and aliases become aliases; whatever this company leaves empty is taken from the other; the later
     * {@code reapplyAfter} wins. A logo this company holds stays; without one nothing is known of its logo, and the
     * postings of both may bring one: the other's picture goes with the other.
     */
    public Company mergedWith(Company other) {
        List<String> merged = aliasesBeside(
                name,
                Stream.of(aliases.stream(), Stream.of(other.name), other.aliases.stream())
                        .flatMap(s -> s));
        LocalDate wait = reapplyAfter;
        LocalDate otherWait = other.reapplyAfter;
        if (wait == null || (otherWait != null && otherWait.isAfter(wait))) {
            wait = otherWait;
        }
        Brief shortBrief = brief.shortBrief();
        Brief fullBrief = brief.fullBrief();
        return new Company(
                id,
                name,
                merged,
                blocked != null ? blocked : other.blocked,
                watched || other.watched,
                target != null ? target : other.target,
                interviewStyle != InterviewStyle.UNKNOWN ? interviewStyle : other.interviewStyle,
                redFlags.isEmpty() ? other.redFlags : redFlags,
                rating != null ? rating : other.rating,
                new Briefs(
                        shortBrief != null ? shortBrief : other.brief.shortBrief(),
                        fullBrief != null ? fullBrief : other.brief.fullBrief()),
                wait,
                logo.stored() ? logo : CompanyLogo.NONE,
                version);
    }

    /** The {@code candidates} in their order, without {@code name} and without repeats, case ignored. */
    private static List<String> aliasesBeside(String name, Stream<String> candidates) {
        List<String> aliases = new ArrayList<>();
        for (String candidate : candidates.toList()) {
            if (!candidate.equalsIgnoreCase(name)
                    && aliases.stream().noneMatch(known -> known.equalsIgnoreCase(candidate))) {
                aliases.add(candidate);
            }
        }
        return aliases;
    }

    /** Whether {@code otherName} is this company's name or one of its aliases. */
    public boolean knownAs(String otherName, CompanyNames names) {
        return Stream.concat(Stream.of(name), aliases.stream()).anyMatch(known -> names.same(known, otherName));
    }

    /** Red flags younger than {@value #RED_FLAG_MONTHS} months on {@code today}. */
    public List<RedFlag> recentRedFlags(LocalDate today) {
        return redFlags.stream().filter(flag -> flag.recent(today)).toList();
    }

    /** Whether a red flag gives the company's vacancies a minus on {@code today}. */
    public boolean hasRecentRedFlag(LocalDate today) {
        return !recentRedFlags(today).isEmpty();
    }

    /** Whether a new vacancy gets the {@link SystemFlag#REAPPLY_WAIT} flag on {@code today}. */
    public boolean reapplyWait(LocalDate today) {
        LocalDate after = reapplyAfter;
        return after != null && today.isBefore(after);
    }

    /** Why the user blocked the company. */
    public record Block(String reason) {

        public Block {
            Texts.requireNonBlank(reason, "reason");
        }
    }

    /**
     * The company is on the user's list of targets.
     *
     * @param city       {@code null} when the list does not name one
     * @param careersUrl {@code null} until the careers page is known
     */
    public record Target(@Nullable String city, @Nullable String careersUrl) {}

    /** What the interviews look like, as far as a brief found out. */
    public enum InterviewStyle {
        UNKNOWN,
        /** Practical tasks, design, talking through experience. */
        PRACTICAL,
        /** Algorithm rounds that need LeetCode-style preparation; the agent suggests the watch list. */
        LEETCODE
    }

    /**
     * A layoff, loss or restructuring.
     *
     * @param source where the fact was found, usually a URL
     * @param date   when it happened
     */
    public record RedFlag(String fact, String source, YearMonth date) {

        public RedFlag {
            Texts.requireNonBlank(fact, "fact");
            Texts.requireNonBlank(source, "source");
            Objects.requireNonNull(date, "date");
        }

        /** Younger than {@value Company#RED_FLAG_MONTHS} months on {@code today}; a future date counts as recent. */
        public boolean recent(LocalDate today) {
            return ChronoUnit.MONTHS.between(date, YearMonth.from(today)) < RED_FLAG_MONTHS;
        }
    }

    /**
     * An employer rating a web search showed.
     *
     * @param reviews {@code null} when the search did not show the number of reviews
     * @param source  the rating site, for example {@code kununu}
     */
    public record EmployerRating(double value, @Nullable Integer reviews, String source) {

        public EmployerRating {
            Texts.requireNonBlank(source, "source");
            if (reviews != null && reviews < 0) {
                throw new InvalidValueException(CompanyRefusal.NEGATIVE_REVIEWS.with());
            }
        }
    }

    /**
     * A page of the web.
     *
     * @param title {@code null} when the search gave none
     */
    public record WebPage(String url, @Nullable String title) {

        public WebPage {
            Objects.requireNonNull(url, "url");
            title = title == null || title.isBlank() ? null : title;
        }

        /** Whether the address is one a browser opens as a page: {@code http} or {@code https} with a host. */
        public boolean isWebAddress() {
            try {
                URI address = new URI(url);
                String scheme = address.getScheme();
                return ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                        && address.getRawAuthority() != null;
            } catch (URISyntaxException e) {
                return false;
            }
        }
    }

    /**
     * The company's briefs.
     *
     * @param shortBrief {@code null} until the rating step writes one
     * @param fullBrief  {@code null} until an application is prepared
     */
    public record Briefs(
            @Nullable Brief shortBrief, @Nullable Brief fullBrief) {

        public static final Briefs NONE = new Briefs(null, null);
    }

    /**
     * A brief in plain text: short paragraphs and "- " lines, with no other markup (no bold, headings or links in
     * brackets); every fact carries its source and date.
     *
     * @param checkedAt when the facts were gathered
     * @param sources   the web pages the search of the brief used, shown under it: web addresses only, each once, at
     *                  most {@value #MAX_SOURCES}; empty when the writer of the brief gives none
     * @param searchSuggestions HTML the provider of the search asks to be shown with the brief, exactly as it sent
     *                  it. It is untrusted: whoever shows it isolates it. Empty when the provider gives none
     */
    public record Brief(String text, LocalDate checkedAt, List<WebPage> sources, List<String> searchSuggestions) {

        /** More pages than this are not kept: the first ones are. */
        public static final int MAX_SOURCES = 20;

        /** A brief older than this is written again. */
        public static final int FRESH_MONTHS = 3;

        public Brief {
            Texts.requireNonBlank(text, "text");
            Objects.requireNonNull(checkedAt, "checkedAt");
            sources = sources.stream()
                    .filter(WebPage::isWebAddress)
                    .collect(Collectors.toMap(WebPage::url, page -> page, (first, same) -> first, LinkedHashMap::new))
                    .values()
                    .stream()
                    .limit(MAX_SOURCES)
                    .toList();
            searchSuggestions = searchSuggestions.stream()
                    .filter(html -> !html.isBlank())
                    .distinct()
                    .toList();
        }

        public Brief(String text, LocalDate checkedAt, List<WebPage> sources) {
            this(text, checkedAt, sources, List.of());
        }

        public Brief(String text, LocalDate checkedAt) {
            this(text, checkedAt, List.of());
        }

        /** Older than {@value #FRESH_MONTHS} months on {@code today}. */
        public boolean stale(LocalDate today) {
            return today.isAfter(checkedAt.plusMonths(FRESH_MONTHS));
        }
    }
}
