package io.github.akolpako.jobscrawler.adapter.out.source.jobsch;

import io.github.akolpako.jobscrawler.adapter.out.source.CrawlerUserAgent;
import io.github.akolpako.jobscrawler.adapter.out.source.EmployerPage;
import io.github.akolpako.jobscrawler.adapter.out.source.HtmlText;
import io.github.akolpako.jobscrawler.adapter.out.source.RetryAfter;
import io.github.akolpako.jobscrawler.adapter.out.source.jobsch.JobsChResponses.Document;
import io.github.akolpako.jobscrawler.adapter.out.source.jobsch.JobsChResponses.JobDetail;
import io.github.akolpako.jobscrawler.adapter.out.source.jobsch.JobsChResponses.LanguageSkill;
import io.github.akolpako.jobscrawler.adapter.out.source.jobsch.JobsChResponses.SearchResponse;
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
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * jobs.ch through its public JSON API. Search is sorted by publication date, newest first; the API
 * has no date filter, so a run reads all pages and the repository drops vacancies already seen.
 */
@Component
public class JobsChSource implements VacancySource {
    private static final Logger log = LoggerFactory.getLogger(JobsChSource.class);

    static final String ID = "jobsch";

    private static final SourceBadge BADGE = new SourceBadge("jobs.ch", "J", "#1f4fd1");
    private static final URI TERMS = URI.create("https://www.jobs.ch/en/terms/");
    /**
     * Off and without keywords: what to search is the user's choice. The site answers JSON quickly, so a second
     * between requests and 400 requests a day.
     */
    private static final SourceConfig DEFAULT_CONFIG =
            SourceConfig.unsaved(ID, false, List.of(), List.of(), new SourceLimits(30, 100, 1000, 60, 400));

    static final String BASE_URL = "https://www.jobs.ch";
    /** Where the postings' pages take their images from, the employer's logo among them. */
    static final String LOGO_STORE = "https://media.jobs.ch/images/";

    /** The API rejects more than 20 rows per page. */
    private static final int ROWS = 20;

    private static final ZoneId SWISS_TIME = ZoneId.of("Europe/Zurich");
    private static final Map<Integer, String> LANGUAGE_LEVELS =
            Map.of(1, "Basic knowledge", 2, "Intermediate", 3, "Fluent", 4, "Native language");
    private static final int MAX_ERROR_BODY = 64 * 1024;
    /**
     * A text this short is only an invitation to the employer's form: such texts had 280 and 401 characters, the
     * shortest real one 1354.
     */
    static final int SHORT_TEXT = 800;

    private final RestClient client;
    private final Clock clock;
    private final EmployerPage employerPage;
    private final AnswerLog answers;

    @Autowired
    public JobsChSource(RestClient.Builder builder, EmployerPage employerPage, Clock clock) {
        this(
                builder.baseUrl(BASE_URL)
                        .defaultHeader(HttpHeaders.USER_AGENT, CrawlerUserAgent.VALUE)
                        .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                        .build(),
                employerPage,
                clock,
                AnswerLog.NONE);
    }

    private JobsChSource(RestClient client, EmployerPage employerPage, Clock clock, AnswerLog answers) {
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
        return new JobsChSource(client, employerPage, clock, answers);
    }

    /**
     * {@link SearchQuery#location()}, when set, goes to the API's {@code location} parameter. The API has no date
     * filter, so {@code period} is not used.
     */
    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative: " + page);
        }
        String request = "jobs.ch search '" + query.keywords() + "' page " + page;
        SearchResponse response = get(uri -> searchUri(uri, query, page), SearchResponse.class, request, false);
        List<Document> documents = response.documents();
        if (documents == null) {
            throw new SourceException(request + ": response has no documents");
        }
        if (response.totalHits() == null) {
            throw new SourceException(request + ": response has no total_hits, not a search result");
        }
        List<VacancyCard> cards =
                documents.stream().map(document -> toCard(document, request)).toList();
        return new SearchPage(cards, cards.isEmpty() || isLastPage(response));
    }

    /**
     * A posting the API marks inactive counts as taken down, like one it answers 404 or 410 for. A short text with a
     * link to the employer's site is replaced by the text of that page when the page has more.
     */
    @Override
    public PostingText fetchText(String externalId) {
        String request = "jobs.ch vacancy " + externalId;
        JobDetail detail = detail(externalId, request);
        if (Boolean.FALSE.equals(detail.isActive())) {
            throw new VacancyNotFoundException(request + ": vacancy is no longer active");
        }
        String text = plainText(detail.template());
        if (text.isEmpty()) {
            text = plainText(detail.templateText());
        }
        String externalUrl = detail.externalUrl();
        if (text.length() < SHORT_TEXT && externalUrl != null && !externalUrl.isBlank()) {
            String employerText = employerText(externalUrl, request);
            text = employerText.length() > text.length() ? employerText : text;
        }
        if (text.isEmpty()) {
            throw new SourceException(request + ": response has no text");
        }
        return new PostingText(text, Attrs.NONE, logo(detail.template()));
    }

    /**
     * The employer's page, or an empty text when it fails: the employer's host is not the source, so its
     * failure neither blocks the source nor loses the short text the source gave.
     */
    private String employerText(String externalUrl, String request) {
        try {
            return employerPage.text(externalUrl, request);
        } catch (SourceException e) {
            log.warn("{}; keeping the short text of jobs.ch", e.getMessage());
            return "";
        }
    }

    /**
     * The employer's logo in the posting's page: the first image of the site's own image store, a square of
     * 320 pixels in the postings seen. The search answer has no logo.
     */
    private static @Nullable String logo(@Nullable String template) {
        if (template == null || template.isBlank()) {
            return null;
        }
        Element image = Jsoup.parse(template).selectFirst("img[src^='" + LOGO_STORE + "']");
        return image == null ? null : image.attr("src").strip();
    }

    /**
     * Open unless the API answers 404 or 410 or marks the posting inactive. Which of the two
     * a freshly taken down posting gets first is not known, so both count.
     */
    @Override
    public boolean isOpen(String externalId) {
        String request = "jobs.ch vacancy " + externalId;
        try {
            return !Boolean.FALSE.equals(detail(externalId, request).isActive());
        } catch (VacancyNotFoundException e) {
            return false;
        }
    }

    private JobDetail detail(String externalId, String request) {
        return get(uri -> uri.path("/api/v1/public/search/job/{id}").build(externalId), JobDetail.class, request, true);
    }

    private static URI searchUri(UriBuilder uri, SearchQuery query, int page) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("query", query.keywords());
        uri.path("/api/v1/public/search").queryParam("query", "{query}");
        String location = query.location();
        if (location != null) {
            uri.queryParam("location", "{location}");
            variables.put("location", location);
        }
        return uri.queryParam("rows", ROWS)
                .queryParam("page", page + 1)
                .queryParam("sort", "date")
                .build(variables);
    }

    private static boolean isLastPage(SearchResponse response) {
        Integer current = response.currentPage();
        Integer total = response.numPages();
        return current == null || total == null || current >= total;
    }

    private static VacancyCard toCard(Document document, String request) {
        String jobId = document.jobId();
        try {
            return new VacancyCard(
                    ID,
                    requireText(jobId, "job_id"),
                    BASE_URL + "/en/vacancies/detail/" + jobId + "/",
                    requireText(document.title(), "title"),
                    blankToNull(document.companyName()),
                    blankToNull(document.place()),
                    postedAt(document),
                    new Attrs(null, null, null, languages(document.languageSkills()), null, null),
                    null);
        } catch (IllegalArgumentException e) {
            throw new SourceException(request + ": invalid vacancy " + jobId + ": " + e.getMessage(), e);
        }
    }

    /** The first publication, so a renewed posting does not look new; the date as it was in Switzerland. */
    private static @Nullable LocalDate postedAt(Document document) {
        OffsetDateTime initial = document.initialPublicationDate();
        OffsetDateTime posted = initial != null ? initial : document.publicationDate();
        return posted == null ? null : posted.atZoneSameInstant(SWISS_TIME).toLocalDate();
    }

    /** For example {@code de: Native language, en: Fluent}; {@code null} when the posting names none. */
    private static @Nullable String languages(@Nullable List<LanguageSkill> skills) {
        if (skills == null) {
            return null;
        }
        String text = skills.stream()
                .map(JobsChSource::language)
                .filter(skill -> !skill.isEmpty())
                .collect(Collectors.joining(", "));
        return text.isEmpty() ? null : text;
    }

    private static String language(LanguageSkill skill) {
        String language = skill.language();
        if (language == null || language.isBlank()) {
            return "";
        }
        Integer level = skill.level();
        String label = level == null ? null : LANGUAGE_LEVELS.get(level);
        return label == null ? language : language + ": " + label;
    }

    private static String plainText(@Nullable String html) {
        return html == null ? "" : HtmlText.toPlainText(html);
    }

    private static String requireText(@Nullable String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is missing");
        }
        return value;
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
        String text = json ? "" : read(response.getBody());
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

    private static String read(InputStream body) throws IOException {
        return new String(body.readNBytes(MAX_ERROR_BODY), StandardCharsets.UTF_8);
    }
}
