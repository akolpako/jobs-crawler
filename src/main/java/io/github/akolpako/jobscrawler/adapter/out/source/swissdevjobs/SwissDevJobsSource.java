package io.github.akolpako.jobscrawler.adapter.out.source.swissdevjobs;

import io.github.akolpako.jobscrawler.adapter.out.source.CrawlerUserAgent;
import io.github.akolpako.jobscrawler.adapter.out.source.EmployerPage;
import io.github.akolpako.jobscrawler.adapter.out.source.RetryAfter;
import io.github.akolpako.jobscrawler.application.port.out.collect.AnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.shared.InvisibleChars;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

/**
 * swissdevjobs.ch through the JSON its own pages call. The site lists every live posting in one answer, so a search
 * is one request and one page; the adapter keeps the postings with the keyword among their technologies or as their
 * category. A posting counts as taken down when the site marks it so or does not know it; an answer without the mark
 * is unknown, and the vacancy stays as it is. Some employers end the title on this site with the city of the posting
 * ({@code Software Engineer - Solothurn}), which other sites do not; the card drops that ending, so the title compares
 * with the same posting elsewhere. An ending that is not the posting's own city stays: {@code Engineer - Backend}.
 */
@Component
public class SwissDevJobsSource implements VacancySource {

    static final String ID = "swissdevjobs";
    static final String BASE_URL = "https://swissdevjobs.ch";
    /**
     * Where the site keeps the employers' logos, named by {@code logoImg} of the list: a square JPEG of 200 pixels.
     */
    static final String LOGO_STORE = "https://static.swissdevjobs.ch/logo-images/";

    /** The site lists jobs in Switzerland, and its salaries are in francs. */
    private static final String CURRENCY = "CHF";
    /** The site answers a client that names itself. */
    static final String USER_AGENT = CrawlerUserAgent.VALUE;

    private static final SourceBadge BADGE = new SourceBadge("swissdevjobs", "S", "#c2410c");
    private static final URI TERMS =
            URI.create("https://static.swissdevjobs.ch/documents/Terms-And-Conditions-2026-current.pdf");
    /**
     * Off and without keywords. The whole list is one request, so a search reads one page; a second between
     * requests and 200 requests a day.
     */
    private static final SourceConfig DEFAULT_CONFIG =
            SourceConfig.unsaved(ID, false, List.of(), List.of(), new SourceLimits(1, 100, 1000, 60, 200));

    private static final ZoneId SWISS_TIME = ZoneId.of("Europe/Zurich");
    private static final Comparator<ListedJob> NEWEST_FIRST =
            Comparator.comparing(SwissDevJobsSource::activeFrom, Comparator.nullsLast(Comparator.reverseOrder()));
    private static final int MAX_ERROR_BODY = 64 * 1024;
    private static final Pattern LOGO_FILE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    /** A title, a dash between spaces and an ending: the ending is dropped when it is the posting's city. */
    private static final Pattern ENDING = Pattern.compile("(.*\\S)\\s+[-\u2013]\\s+([^-\u2013]+)");

    private final RestClient client;
    private final Clock clock;
    private final EmployerPage employerPage;
    private final AnswerLog answers;

    @Autowired
    public SwissDevJobsSource(RestClient.Builder builder, EmployerPage employerPage, Clock clock) {
        this(
                builder.baseUrl(BASE_URL)
                        .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                        .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                        .build(),
                employerPage,
                clock,
                AnswerLog.NONE);
    }

    private SwissDevJobsSource(RestClient client, EmployerPage employerPage, Clock clock, AnswerLog answers) {
        this.client = client;
        this.employerPage = employerPage;
        this.clock = clock;
        this.answers = answers;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> countries() {
        return Set.of("CH");
    }

    @Override
    public SourceBadge badge() {
        return BADGE;
    }

    @Override
    public Optional<URI> termsUrl() {
        return Optional.of(TERMS);
    }

    @Override
    public SourceConfig defaultConfig() {
        return DEFAULT_CONFIG;
    }

    /** Keeps nothing of the site between requests: only the one who hears its answers differs. */
    @Override
    public VacancySource session(AnswerLog answers) {
        return new SwissDevJobsSource(client, employerPage, clock, answers);
    }

    /**
     * The keyword matches a technology or the category of a posting, whole and ignoring case: {@code java} does not
     * match {@code JavaScript}. {@link SearchQuery#location()}, when set, is the city of the office or the region the
     * site files it under, ignoring case and accents ({@code Zurich} matches {@code Zürich}). Every page but the first
     * is empty and asks nothing; {@code period} is not used.
     */
    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative: " + page);
        }
        if (page > 0) {
            return new SearchPage(List.of(), true);
        }
        String request = "swissdevjobs search '" + query.keywords() + "'";
        ListedJob[] jobs = get(uri -> uri.path("/api/jobsLight").build(), ListedJob[].class, request, false);
        Map<String, VacancyCard> cards = Arrays.stream(jobs)
                .filter(Objects::nonNull)
                .filter(job -> isFound(job, query))
                .sorted(NEWEST_FIRST)
                .map(SwissDevJobsSource::toCard)
                .flatMap(Optional::stream)
                .collect(Collectors.toMap(
                        VacancyCard::externalId, card -> card, (first, second) -> first, LinkedHashMap::new));
        return new SearchPage(List.copyOf(cards.values()), true);
    }

    /**
     * The text fields of the posting with its experience level and employment type as lines after them. A posting
     * without text gets the text of its page on the employer's site.
     */
    @Override
    public PostingText fetchText(String externalId) {
        String request = "swissdevjobs vacancy " + externalId;
        JobWithUrl job = job(externalId, request);
        if (Boolean.TRUE.equals(job.isDisabledOrOutdated())) {
            throw new VacancyNotFoundException(request + ": vacancy is disabled or outdated");
        }
        String text = job.text();
        String redirect = job.redirectJobUrl();
        if (text.isEmpty() && redirect != null && !redirect.isBlank()) {
            text = employerPage.text(redirect, request);
        }
        if (text.isEmpty()) {
            throw new SourceException(request + ": response has no text");
        }
        return PostingText.of(InvisibleChars.remove(
                Stream.concat(Stream.of(text), job.facts()).collect(Collectors.joining("\n"))));
    }

    /** Throws {@link SourceException} when the answer lacks the mark of a taken down posting. */
    @Override
    public boolean isOpen(String externalId) {
        String request = "swissdevjobs vacancy " + externalId;
        Boolean takenDown;
        try {
            takenDown = job(externalId, request).isDisabledOrOutdated();
        } catch (VacancyNotFoundException e) {
            return false;
        }
        if (takenDown == null) {
            throw new SourceException(request + ": cannot tell whether it is open, isDisabledOrOutdated is missing");
        }
        return !takenDown;
    }

    private JobWithUrl job(String externalId, String request) {
        JobWithUrl job =
                get(uri -> uri.path("/api/jobWithUrl/{jobUrl}").build(externalId), JobWithUrl.class, request, true);
        if (!externalId.equals(job.jobUrl())) {
            throw new SourceException(request + ": response is of another posting " + job.jobUrl());
        }
        return job;
    }

    private static boolean isFound(ListedJob job, SearchQuery query) {
        String keyword = query.keywords().strip();
        List<String> technologies = job.technologies();
        boolean technology = keyword.equalsIgnoreCase(job.techCategory())
                || technologies != null && technologies.stream().anyMatch(keyword::equalsIgnoreCase);
        String location = query.location();
        if (!technology || location == null) {
            return technology;
        }
        String place = plain(location);
        return place.equals(plain(job.actualCity())) || place.equals(plain(job.cityCategory()));
    }

    /** Lower case without accents, for comparing places. */
    private static String plain(@Nullable String value) {
        if (value == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(value.strip(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    /** Empty for an entry without address or name: one broken entry does not fail the search. */
    private static Optional<VacancyCard> toCard(ListedJob job) {
        String jobUrl = blankToNull(job.jobUrl());
        String name = blankToNull(job.name());
        if (jobUrl == null || name == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new VacancyCard(
                    ID,
                    jobUrl,
                    BASE_URL + "/jobs/" + jobUrl,
                    withoutCity(name, job.actualCity()),
                    blankToNull(job.company()),
                    blankToNull(job.actualCity()),
                    postedAt(job),
                    new Attrs(
                            job.annualSalaryFrom(),
                            job.annualSalaryTo(),
                            job.annualSalaryFrom() == null && job.annualSalaryTo() == null ? null : CURRENCY,
                            blankToNull(job.language()),
                            blankToNull(job.workplace()),
                            blankToNull(job.jobType())),
                    logo(job.logoImg())));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String withoutCity(String name, @Nullable String city) {
        Matcher matcher = ENDING.matcher(name.strip());
        if (city == null || !matcher.matches() || !plain(matcher.group(2)).equals(plain(city))) {
            return name;
        }
        return matcher.group(1);
    }

    /** The list names the file alone; a name that is not a plain file name is no logo. */
    private static @Nullable String logo(@Nullable String logoImg) {
        String file = blankToNull(logoImg);
        if (file == null || !LOGO_FILE.matcher(file).matches()) {
            return null;
        }
        return LOGO_STORE + file;
    }

    private static @Nullable OffsetDateTime activeFrom(ListedJob job) {
        return job.activeFrom();
    }

    /** The day the posting went live, as it was in Switzerland. */
    private static @Nullable LocalDate postedAt(ListedJob job) {
        OffsetDateTime activeFrom = job.activeFrom();
        return activeFrom == null
                ? null
                : activeFrom.atZoneSameInstant(SWISS_TIME).toLocalDate();
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private <T> T get(Function<UriBuilder, URI> uri, Class<T> type, String request, boolean vacancyLookup) {
        try {
            return client.get().uri(uri).exchangeForRequiredValue((httpRequest, response) -> {
                SiteAnswer answer = SiteAnswer.of(
                        response.getStatusCode().value(), response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
                try {
                    return read(response, type, request, vacancyLookup);
                } finally {
                    answers.answered(answer);
                }
            });
        } catch (ResourceAccessException e) {
            throw new SourceUnavailableException(request + ": " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw new SourceException(request + ": " + e.getMessage(), e);
        }
    }

    private <T> T read(ConvertibleClientHttpResponse response, Class<T> type, String request, boolean vacancyLookup)
            throws IOException {
        HttpStatusCode status = response.getStatusCode();
        MediaType contentType = response.getHeaders().getContentType();
        boolean json = contentType != null && contentType.isCompatibleWith(MediaType.APPLICATION_JSON);
        if (status.is2xxSuccessful() && json) {
            T body = response.bodyTo(type);
            if (body == null) {
                throw new SourceException(request + ": empty response");
            }
            return body;
        }
        String text = json ? "" : new String(response.getBody().readNBytes(MAX_ERROR_BODY), StandardCharsets.UTF_8);
        throw failure(status, text, request, vacancyLookup, RetryAfter.of(response.getHeaders(), clock));
    }

    private static SourceException failure(
            HttpStatusCode status, String body, String request, boolean vacancyLookup, @Nullable Instant retryAfter) {
        String what = request + ": HTTP " + status.value();
        if (status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)
                || status.isSameCodeAs(HttpStatus.FORBIDDEN)
                || body.toLowerCase(Locale.ROOT).contains("captcha")) {
            return new SourceBlockedException(what + ", blocked", retryAfter);
        }
        if (status.is5xxServerError()) {
            return new SourceUnavailableException(what);
        }
        if (vacancyLookup && (status.isSameCodeAs(HttpStatus.NOT_FOUND) || status.isSameCodeAs(HttpStatus.GONE))) {
            return new VacancyNotFoundException(what + ", vacancy not found");
        }
        return new SourceException(status.is2xxSuccessful() ? what + ", not a JSON response" : what);
    }
}
