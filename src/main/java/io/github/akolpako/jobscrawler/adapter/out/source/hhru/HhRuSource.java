package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import io.github.akolpako.jobscrawler.adapter.out.source.CrawlerUserAgent;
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
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

/**
 * hh.ru, the largest job site of Russia, through its search page and the pages of its vacancies, without an account.
 * Everything is read from the state the pages carry as JSON ({@link PageState}), not from their markup. Redirects are
 * not followed, cookies are not kept, and a check page counts as a block.
 */
@Component
public class HhRuSource implements VacancySource {

    static final String ID = "hhru";
    static final String BASE_URL = "https://hh.ru";

    private static final SourceBadge BADGE = new SourceBadge("hh.ru", "H", "#b91c1c");
    /**
     * Off and without keywords. A page weighs over a megabyte and the site guards itself against bots, so five
     * seconds between requests, two pages a search, 20 texts a run and 200 requests a day.
     */
    private static final SourceConfig DEFAULT_CONFIG =
            SourceConfig.unsaved(ID, false, List.of(), List.of(), new SourceLimits(2, 20, 5000, 60, 200));

    private static final URI TERMS = URI.create("https://hh.ru/terms");
    private static final int MAX_BODY = 4 * 1024 * 1024;
    private static final Pattern NUMBER = Pattern.compile("[1-9]\\d{0,17}");
    private static final List<String> CHECK_LOCATIONS = List.of("captcha", "challenge", "ddos", "login");
    private static final Set<Integer> REFUSALS = Set.of(
            HttpStatus.FORBIDDEN.value(),
            HttpStatus.TOO_MANY_REQUESTS.value(),
            HttpStatus.UNAVAILABLE_FOR_LEGAL_REASONS.value());

    private final RestClient client;
    private final Clock clock;
    private final AnswerLog answers;

    @Autowired
    public HhRuSource(RestClient.Builder builder, Clock clock) {
        this(
                builder.baseUrl(BASE_URL)
                        .defaultHeader(HttpHeaders.USER_AGENT, CrawlerUserAgent.VALUE)
                        .defaultHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)
                        .build(),
                clock,
                AnswerLog.NONE);
    }

    private HhRuSource(RestClient client, Clock clock, AnswerLog answers) {
        this.client = client;
        this.clock = clock;
        this.answers = answers;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> countries() {
        return Set.of("RU");
    }

    @Override
    public Optional<URI> termsUrl() {
        return Optional.of(TERMS);
    }

    @Override
    public SourceBadge badge() {
        return BADGE;
    }

    @Override
    public SourceConfig defaultConfig() {
        return DEFAULT_CONFIG;
    }

    /** Keeps nothing of the site between requests: only the one who hears its answers differs. */
    @Override
    public VacancySource session(AnswerLog answers) {
        return new HhRuSource(client, clock, answers);
    }

    /** The site searches all of Russia or one region whose number is known. */
    @Override
    public Optional<Message> locationRefusal(String location) {
        return SiteRegions.numberOf(location).isPresent()
                ? Optional.empty()
                : Optional.of(HhRuRefusal.NOT_A_REGION.with(location));
    }

    /**
     * Newest first. Without a location all of Russia is named to the site, which otherwise searches other countries
     * too. The site takes the period in whole days.
     */
    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative: " + page);
        }
        String request = "hh.ru search '" + query.keywords() + "' page " + page;
        int region = region(query.location(), request);
        PageState state = get(uri -> searchUri(uri, query.keywords(), region, days(period), page), request, false);
        return SearchResults.parse(state, ID, page).orElseThrow(() -> notExpected(state, request, "not a search page"));
    }

    @Override
    public PostingText fetchText(String externalId) {
        String request = "hh.ru vacancy " + externalId;
        VacancyPage page = vacancy(externalId, request);
        if (Boolean.TRUE.equals(page.archived())) {
            throw new VacancyNotFoundException(request + ": vacancy is in the archive");
        }
        page.unknownSkills().ifPresent(shape -> {
            throw new SourceException(request + ": key skills of an unknown shape: " + shape);
        });
        String text = page.text();
        if (text.isEmpty()) {
            throw new SourceException(request + ": response has no text");
        }
        return new PostingText(text, page.attrs());
    }

    /** Closed when the site does not find the vacancy or keeps it in the archive. */
    @Override
    public boolean isOpen(String externalId) {
        String request = "hh.ru vacancy " + externalId;
        VacancyPage page;
        try {
            page = vacancy(externalId, request);
        } catch (VacancyNotFoundException e) {
            return false;
        }
        Boolean archived = page.archived();
        if (archived == null) {
            throw new SourceException(request + ": the page does not say whether it is open");
        }
        return !archived;
    }

    private VacancyPage vacancy(String externalId, String request) {
        if (!NUMBER.matcher(externalId).matches()) {
            throw new SourceException(request + ": not a number of a vacancy");
        }
        PageState state = get(uri -> uri.path("/vacancy/{id}").build(externalId), request, true);
        VacancyPage page = VacancyPage.of(state)
                .orElseThrow(() -> notExpected(state, request, "not a vacancy page, unknown whether open"));
        if (!page.isOf(externalId)) {
            throw new SourceException(request + ": the page is of another vacancy, unknown whether open");
        }
        return page;
    }

    private static int region(@Nullable String location, String request) {
        if (location == null) {
            return SiteRegions.RUSSIA;
        }
        return SiteRegions.numberOf(location)
                .orElseThrow(() -> new SourceException(
                        request + ": " + HhRuRefusal.NOT_A_REGION.with(location).in(MainLanguage.EN)));
    }

    /** Rounded up, so the period asked for is always covered. */
    private static long days(Duration period) {
        return Math.max(1, period.plusDays(1).minusNanos(1).toDays());
    }

    private static URI searchUri(UriBuilder uri, String keywords, int region, long days, int page) {
        return uri.path("/search/vacancy")
                .queryParam("text", "{text}")
                .queryParam("area", region)
                .queryParam("order_by", "publication_time")
                .queryParam("search_period", days)
                .queryParam("page", page)
                .build(Map.of("text", keywords));
    }

    /** A page without the state asked for: the site's check when it shows one, else an answer of unknown shape. */
    private static SourceException notExpected(PageState page, String request, String what) {
        return page.isCheck()
                ? new SourceBlockedException(request + ": the site answered with a check page")
                : new SourceException(request + ": " + what);
    }

    private PageState get(Function<UriBuilder, URI> uri, String request, boolean vacancy) {
        Answer answer;
        try {
            answer = client.get().uri(uri).exchange((httpRequest, response) -> read(response), false);
        } catch (ResourceAccessException e) {
            throw new SourceUnavailableException(request + ": " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw new SourceException(request + ": " + e.getMessage(), e);
        }
        if (answer == null) {
            throw new SourceException(request + ": empty response");
        }
        return answer.page(request, vacancy, clock);
    }

    private Answer read(ClientHttpResponse response) throws IOException {
        HttpStatusCode status = response.getStatusCode();
        HttpHeaders headers = HttpHeaders.copyOf(response.getHeaders());
        try {
            byte[] body = response.getBody().readNBytes(MAX_BODY + 1);
            return new Answer(
                    status, headers, body.length > MAX_BODY ? null : new String(body, StandardCharsets.UTF_8));
        } finally {
            answers.answered(SiteAnswer.of(status.value(), headers.getFirst(HttpHeaders.RETRY_AFTER)));
        }
    }

    /**
     * One answer of the site, its body read up to {@link #MAX_BODY}.
     *
     * @param body {@code null} when it is longer than the limit
     */
    private record Answer(
            HttpStatusCode status,
            HttpHeaders headers,
            @Nullable String body) {

        /** The page answered 200; throws what any other answer means. */
        PageState page(String request, boolean vacancy, Clock clock) {
            String what = request + ": HTTP " + status.value();
            if (REFUSALS.contains(status.value())) {
                throw new SourceBlockedException(what + ", blocked", RetryAfter.of(headers, clock));
            }
            if (status.is3xxRedirection()) {
                throw redirect(what);
            }
            PageState page = PageState.of(body == null ? "" : body);
            if (!status.is2xxSuccessful()) {
                throw failure(page, what, vacancy, clock);
            }
            MediaType type = headers.getContentType();
            if (type == null || !type.isCompatibleWith(MediaType.TEXT_HTML)) {
                throw new SourceException(what + ", not HTML: " + type);
            }
            if (body == null) {
                throw new SourceException(what + ", response too large");
            }
            return page;
        }

        private SourceException failure(PageState page, String what, boolean vacancy, Clock clock) {
            if (page.isCheck()) {
                return new SourceBlockedException(what + ", a check page", RetryAfter.of(headers, clock));
            }
            if (status.is5xxServerError()) {
                return new SourceUnavailableException(what);
            }
            if (vacancy && (status.isSameCodeAs(HttpStatus.NOT_FOUND) || status.isSameCodeAs(HttpStatus.GONE))) {
                return new VacancyNotFoundException(what + ", vacancy not found", page.state() == null);
            }
            return new SourceException(what);
        }

        private SourceException redirect(String what) {
            URI location = headers.getLocation();
            String target = location == null ? "" : location.toString().toLowerCase(Locale.ROOT);
            return CHECK_LOCATIONS.stream().anyMatch(target::contains)
                    ? new SourceBlockedException(what + ", redirected to a check: " + location)
                    : new SourceException(what + ", redirected to " + location);
        }
    }
}
