package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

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
import io.github.akolpako.jobscrawler.domain.place.CountryNames;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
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
 * Tecnoempleo, a site of IT jobs in Spain, through its search page and the pages of its postings, without an account.
 * The search lists postings newest first and takes a province by the number its form gives it; a run reads the first
 * pages and the repository drops vacancies already seen. The date of a card, {@code postedAt}, is the day the posting
 * was last updated: the card gives no other. Redirects are not followed, cookies are not kept, and the site's check
 * pages count as a block.
 */
@Component
public class TecnoempleoSource implements VacancySource {

    static final String ID = "tecnoempleo";
    static final String BASE_URL = "https://" + PostingPath.HOST;

    private static final SourceBadge BADGE = new SourceBadge("Tecnoempleo", "T", "#0e7490");
    /**
     * Off and without keywords. Every page is a whole HTML page of a small site, so five seconds between requests,
     * three pages a search and 300 requests a day.
     */
    private static final SourceConfig DEFAULT_CONFIG =
            SourceConfig.unsaved(ID, false, List.of(), List.of(), new SourceLimits(3, 100, 5000, 60, 300));

    private static final String SPAIN = "ES";
    private static final URI TERMS = URI.create("https://www.tecnoempleo.com/politicaymarco.php");
    private static final int MAX_BODY = 2 * 1024 * 1024;
    private static final List<String> CHECK_SIGNS =
            List.of("cf-chl", "cf-turnstile", "captcha", "_incapsula_resource", "g-recaptcha", "hcaptcha");
    private static final List<String> CHECK_LOCATIONS = List.of("/cdn-cgi/", "captcha", "challenge", "login", "acceso");
    private static final String CF_MITIGATED = "cf-mitigated";

    private final RestClient client;
    private final Clock clock;
    private final AnswerLog answers;

    @Autowired
    public TecnoempleoSource(RestClient.Builder builder, Clock clock) {
        this(
                builder.baseUrl(BASE_URL)
                        .defaultHeader(HttpHeaders.USER_AGENT, CrawlerUserAgent.VALUE)
                        .defaultHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)
                        .build(),
                clock,
                AnswerLog.NONE);
    }

    private TecnoempleoSource(RestClient client, Clock clock, AnswerLog answers) {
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
        return Set.of(SPAIN);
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
        return new TecnoempleoSource(client, clock, answers);
    }

    /** The site searches all of Spain, one of its provinces or a region that is one province. */
    @Override
    public Optional<Message> locationRefusal(String location) {
        return isSpain(location) || Provinces.codeOf(location).isPresent()
                ? Optional.empty()
                : Optional.of(TecnoempleoRefusal.NOT_A_PROVINCE.with(location));
    }

    /** The site has no date filter, so {@code period} is not used. */
    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative: " + page);
        }
        String request = "Tecnoempleo search '" + query.keywords() + "' page " + page;
        Integer province = province(query.location(), request);
        Answer answer = get(uri -> searchUri(uri, query.keywords(), province, page), request, false);
        Document document = Jsoup.parse(answer.body(), BASE_URL);
        return SearchResults.parse(document, ID).orElseThrow(() -> notExpected(answer, request, "not a search page"));
    }

    @Override
    public PostingText fetchText(String externalId) {
        String request = "Tecnoempleo vacancy " + externalId;
        PostingPage page = posting(externalId, request);
        String text = page.text();
        if (text.isEmpty()) {
            throw new SourceException(request + ": response has no text");
        }
        return new PostingText(text, page.attrs(), page.logoUrl());
    }

    /** Closed only when the site answers 404 or 410: no other sign of a taken down posting is known. */
    @Override
    public boolean isOpen(String externalId) {
        String request = "Tecnoempleo vacancy " + externalId;
        try {
            posting(externalId, request);
            return true;
        } catch (VacancyNotFoundException e) {
            return false;
        }
    }

    private PostingPage posting(String externalId, String request) {
        List<String> segments = PostingPath.segments(externalId)
                .orElseThrow(() -> new SourceException(request + ": not a posting path of the site"));
        Answer answer = get(uri -> postingUri(uri, segments), request, true);
        PostingPage page = PostingPage.of(Jsoup.parse(answer.body(), BASE_URL));
        if (!page.isPosting()) {
            throw notExpected(answer, request, "not a posting page, unknown whether open");
        }
        if (!page.isPostingOf(PostingPath.number(segments))) {
            throw new SourceException(
                    request + ": the page is of another posting, unknown whether open: " + page.canonical());
        }
        return page;
    }

    private static boolean isSpain(String location) {
        return CountryNames.codeOf(location).filter(SPAIN::equals).isPresent();
    }

    private static @Nullable Integer province(@Nullable String location, String request) {
        if (location == null || isSpain(location)) {
            return null;
        }
        return Provinces.codeOf(location)
                .orElseThrow(() -> new SourceException(request + ": "
                        + TecnoempleoRefusal.NOT_A_PROVINCE.with(location).in(MainLanguage.EN)));
    }

    private static URI searchUri(UriBuilder uri, String keywords, @Nullable Integer province, int page) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("te", keywords);
        uri.path("/ofertas-trabajo/").queryParam("te", "{te}");
        if (province != null) {
            uri.queryParam("pr", province);
        }
        if (page > 0) {
            uri.queryParam("pagina", page + 1);
        }
        return uri.build(variables);
    }

    private static URI postingUri(UriBuilder uri, List<String> segments) {
        Map<String, Object> variables = new HashMap<>();
        String[] names = new String[segments.size()];
        for (int i = 0; i < segments.size(); i++) {
            names[i] = "{s" + i + "}";
            variables.put("s" + i, segments.get(i));
        }
        return uri.pathSegment(names).build(variables);
    }

    /** A page without the structure asked for: the site's check when it shows one, else an answer of unknown shape. */
    private static SourceException notExpected(Answer answer, String request, String what) {
        if (hasCheckSign(answer.body())) {
            return new SourceBlockedException(request + ": the site answered with a check page");
        }
        return new SourceException(request + ": " + what);
    }

    private Answer get(Function<UriBuilder, URI> uri, String request, boolean posting) {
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
        answer.requireUsable(request, posting, clock);
        return answer;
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

    private static boolean hasCheckSign(String body) {
        String lower = body.toLowerCase(Locale.ROOT);
        return CHECK_SIGNS.stream().anyMatch(lower::contains);
    }

    /**
     * One answer of the site, its body read up to {@link #MAX_BODY}.
     *
     * @param readBody {@code null} when the body is longer than the limit
     */
    private record Answer(
            HttpStatusCode status,
            HttpHeaders headers,
            @Nullable String readBody) {

        String body() {
            return readBody == null ? "" : readBody;
        }

        /** Throws what the answer means unless it is a page of HTML answered 200. */
        void requireUsable(String request, boolean posting, Clock clock) {
            String what = request + ": HTTP " + status.value();
            if (headers.containsHeader(CF_MITIGATED)
                    || status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)
                    || status.isSameCodeAs(HttpStatus.FORBIDDEN)) {
                throw new SourceBlockedException(what + ", blocked", RetryAfter.of(headers, clock));
            }
            if (status.is3xxRedirection()) {
                throw redirect(what);
            }
            if (status.is5xxServerError()) {
                throw hasCheckSign(body())
                        ? new SourceBlockedException(what + ", a check page", RetryAfter.of(headers, clock))
                        : new SourceUnavailableException(what);
            }
            if (posting && (status.isSameCodeAs(HttpStatus.NOT_FOUND) || status.isSameCodeAs(HttpStatus.GONE))) {
                throw new VacancyNotFoundException(what + ", vacancy not found");
            }
            if (!status.is2xxSuccessful()) {
                throw new SourceException(what);
            }
            MediaType type = headers.getContentType();
            if (type == null || !type.isCompatibleWith(MediaType.TEXT_HTML)) {
                throw new SourceException(what + ", not HTML: " + type);
            }
            if (readBody == null) {
                throw new SourceException(what + ", response too large");
            }
        }

        private SourceException redirect(String what) {
            URI location = headers.getLocation();
            String target = location == null ? "" : location.toString().toLowerCase(Locale.ROOT);
            if (CHECK_LOCATIONS.stream().anyMatch(target::contains)) {
                return new SourceBlockedException(what + ", redirected to a check: " + location);
            }
            return new SourceException(what + ", redirected to " + location);
        }
    }
}
