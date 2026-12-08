package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import io.github.akolpako.jobscrawler.adapter.out.source.RetryAfter;
import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.RequestJournal.Heard;
import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.RequestJournal.Sent;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * The requests of one collection run to LinkedIn: they share the cookies the site sets for the guest, and a search
 * names the search page it came from. A new session starts without cookies.
 */
final class LinkedInSession implements VacancySource {

    private static final int CARDS_PER_PAGE = 10;
    static final int MAX_BODY = 1024 * 1024;
    private static final int BLOCKED_BY_LINKEDIN = 999;
    /** The cookie the site's check page sets and reads before it loads the address again. */
    private static final String CHECK_COOKIE = "ccookie";

    private static final List<String> LOGIN_PATHS = List.of("/login", "/authwall", "/checkpoint", "/uas/");

    /**
     * The search page without parameters: a posting or a check whether it is open does not know the query it was
     * found by.
     */
    private static final String SEARCH_PAGE = LinkedInSource.BASE_URL + "/jobs/search/";

    private final LinkedInSource source;
    private final RestClient client;
    private final Clock clock;
    private final GuestCookies cookies = new GuestCookies();
    private final RequestJournal journal = new RequestJournal();

    LinkedInSession(LinkedInSource source, RestClient client, Clock clock) {
        this.source = source;
        this.client = client;
        this.clock = clock;
    }

    @Override
    public String id() {
        return source.id();
    }

    @Override
    public Set<String> countries() {
        return source.countries();
    }

    @Override
    public SourceBadge badge() {
        return source.badge();
    }

    @Override
    public SourceConfig defaultConfig() {
        return source.defaultConfig();
    }

    @Override
    public List<SourceRequest> journal() {
        return journal.requests();
    }

    /**
     * A page without cards is the last one. A page after the first that the site refuses with a client error, short
     * of a block or the site's check, also ends the search. The first page always has cards: a search that matches nothing gets
     * unrelated postings, so a first page without a card that can be read is an answer the adapter does not know.
     */
    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative: " + page);
        }
        String request = "LinkedIn search '" + query.keywords() + "' page " + page;
        Answer answer = get(
                uri -> searchUri(uri, query, period, page),
                referer(query),
                request,
                new Sent(RequestEndpoint.SEARCH, "start=" + page * CARDS_PER_PAGE, clock.instant()));
        if (page > 0 && answer.status().is4xxClientError() && !answer.isBlock() && !answer.isCheck()) {
            return new SearchPage(List.of(), true);
        }
        String body = answer.requireOk(request);
        SearchCards cards = SearchCards.parse(body);
        if (cards.items() == 0 && containsCaptcha(body)) {
            journal.endLastAs(RequestOutcome.BLOCKED);
            throw new SourceBlockedException(request + ": captcha, blocked");
        }
        if (page == 0 && cards.cards().isEmpty()) {
            journal.endLastAs(RequestOutcome.ERROR);
            throw new SourceException(
                    request + ": no card on the first page (" + cards.items() + " list items), not a search result");
        }
        return new SearchPage(cards.cards(), cards.items() == 0);
    }

    /**
     * The employment type of the posting's criteria comes with the text: the search card does not have it. The logo
     * of the top card comes with it too. A fragment
     * without a description or of another posting is a text not received, not a vacancy taken down.
     */
    @Override
    public PostingText fetchText(String externalId) {
        String request = "LinkedIn vacancy " + externalId;
        JobPosting posting = posting(externalId, request);
        if (posting.closed() && !posting.applyButton()) {
            throw new VacancyNotFoundException(request + ": no longer accepting applications");
        }
        if (posting.text().isEmpty()) {
            journal.endLastAs(RequestOutcome.ERROR);
            throw new SourceException(request + ": response has no description");
        }
        return new PostingText(posting.text(), posting.attrs(), posting.logoUrl());
    }

    /**
     * A posting the site answers "not found" for without a page is closed. Throws {@link SourceException} when the top
     * card does not tell: the banner and the button agree or are gone.
     */
    @Override
    public boolean isOpen(String externalId) {
        String request = "LinkedIn vacancy " + externalId;
        JobPosting posting;
        try {
            posting = posting(externalId, request);
        } catch (VacancyNotFoundException e) {
            return false;
        }
        if (posting.closed() != posting.applyButton()) {
            return posting.applyButton();
        }
        journal.endLastAs(RequestOutcome.ERROR);
        throw new SourceException(request + ": cannot tell whether it is open (closed banner " + posting.closed()
                + ", apply button " + posting.applyButton() + ")");
    }

    /** @throws VacancyNotFoundException when the site answers "not found" with an empty body */
    private JobPosting posting(String externalId, String request) {
        Answer answer = get(
                uri -> uri.path("/jobs-guest/jobs/api/jobPosting/{id}").build(externalId),
                SEARCH_PAGE,
                request,
                new Sent(RequestEndpoint.POSTING, externalId, clock.instant()));
        if (answer.status().isSameCodeAs(HttpStatus.NOT_FOUND) && answer.body().isBlank()) {
            throw new VacancyNotFoundException(request + ": HTTP 404 without a page", true);
        }
        String body = answer.requireOk(request);
        JobPosting posting = JobPosting.parse(body);
        if (!posting.isOf(externalId)) {
            if (posting.numbers().isEmpty() && containsCaptcha(body)) {
                journal.endLastAs(RequestOutcome.BLOCKED);
                throw new SourceBlockedException(request + ": captcha, blocked");
            }
            journal.endLastAs(RequestOutcome.ERROR);
            throw new SourceException(request + ": response is not of this posting " + posting.numbers());
        }
        return posting;
    }

    private static URI searchUri(UriBuilder uri, SearchQuery query, Duration period, int page) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("keywords", query.keywords());
        uri.path("/jobs-guest/jobs/api/seeMoreJobPostings/search").queryParam("keywords", "{keywords}");
        String location = query.location();
        if (location != null) {
            uri.queryParam("location", "{location}");
            variables.put("location", location);
        }
        return uri.queryParam("f_TPR", "r" + period.toSeconds())
                .queryParam("f_JT", "F")
                .queryParam("start", page * CARDS_PER_PAGE)
                .build(variables);
    }

    /** The search page of the site a person would see the results on. */
    private static String referer(SearchQuery query) {
        UriComponentsBuilder page =
                UriComponentsBuilder.fromUriString(SEARCH_PAGE).queryParam("keywords", query.keywords());
        String location = query.location();
        if (location != null) {
            page.queryParam("location", location);
        }
        return page.encode().build().toUriString();
    }

    /**
     * Sends one attempt and writes it into the journal of the session, with or without an answer.
     *
     * @param referer the search page whose script sends the request
     */
    private Answer get(Function<UriBuilder, URI> uri, String referer, String request, Sent sent) {
        try {
            return client.get()
                    .uri(uri)
                    .headers(headers -> browserHeaders(headers, referer))
                    .exchange(
                            (httpRequest, response) -> answer(
                                    sent,
                                    response.getStatusCode(),
                                    response.getHeaders(),
                                    response.getBody().readNBytes(MAX_BODY)),
                            false);
        } catch (ResourceAccessException e) {
            journal.add(sent, clock.instant(), Heard.noAnswer(RequestOutcome.UNAVAILABLE));
            throw new SourceUnavailableException(request + ": " + e.getMessage(), e);
        } catch (RestClientException e) {
            journal.add(sent, clock.instant(), Heard.noAnswer(RequestOutcome.ERROR));
            throw new SourceException(request + ": " + e.getMessage(), e);
        }
    }

    private void browserHeaders(HttpHeaders headers, String referer) {
        ChromeHeaders.of(referer, cookies.header().orElse(null))
                .forEach(header -> headers.set(header.getKey(), header.getValue()));
    }

    /**
     * Writes the answer into the journal and takes its cookies when it is neither a block nor the site's check: a
     * repeat goes without them.
     */
    private Answer answer(Sent sent, HttpStatusCode status, HttpHeaders headers, byte[] body) {
        Answer answer = new Answer(
                status,
                headers.getLocation(),
                RetryAfter.of(headers, clock),
                List.copyOf(headers.headerNames()),
                new String(body, StandardCharsets.UTF_8));
        journal.add(sent, clock.instant(), Heard.answer(status.value(), answer.outcome(sent.endpoint()), headers));
        if (!answer.isTooManyRequests() && !answer.isBlock()) {
            cookies.take(headers.getOrEmpty(HttpHeaders.SET_COOKIE), clock.instant());
        }
        return answer;
    }

    private static boolean containsCaptcha(String body) {
        return body.toLowerCase(Locale.ROOT).contains("captcha");
    }

    /**
     * What the site answered; the body is read whatever the status, to tell a captcha page.
     *
     * @param retryAfter what the answer's {@code Retry-After} named; {@code null} when it named nothing readable
     * @param headers    the names of the answer's headers
     */
    private record Answer(
            HttpStatusCode status,
            @Nullable URI location,
            @Nullable Instant retryAfter,
            List<String> headers,
            String body) {

        /** The body of a 200, or the exception the status means. A redirect is never followed. */
        String requireOk(String request) {
            if (status.isSameCodeAs(HttpStatus.OK)) {
                return body;
            }
            String what = request + ": HTTP " + status.value();
            if (isCheck()) {
                throw new SourceThrottledException(what, headers);
            }
            if (isBlock()) {
                throw new SourceBlockedException(what + ", blocked", retryAfter, headers);
            }
            if (status.is5xxServerError()) {
                throw new SourceUnavailableException(what);
            }
            throw new SourceException(status.is3xxRedirection() ? what + ", redirect to " + location : what);
        }

        /** How the journal names this answer by its status; the request renames it when the page says otherwise. */
        RequestOutcome outcome(RequestEndpoint endpoint) {
            if (status.isSameCodeAs(HttpStatus.OK)) {
                return RequestOutcome.OK;
            }
            if (isCheck()) {
                return RequestOutcome.THROTTLED;
            }
            if (isBlock()) {
                return RequestOutcome.BLOCKED;
            }
            if (endpoint == RequestEndpoint.POSTING && status.isSameCodeAs(HttpStatus.NOT_FOUND) && body.isBlank()) {
                return RequestOutcome.GONE;
            }
            return status.is5xxServerError() ? RequestOutcome.UNAVAILABLE : RequestOutcome.ERROR;
        }

        /**
         * The site's check: a 429 whose page reads the check cookie, without {@code Retry-After}. The same request
         * passes after a short wait more often than not.
         */
        boolean isCheck() {
            return isTooManyRequests()
                    && body.contains(CHECK_COOKIE)
                    && headers.stream().noneMatch(HttpHeaders.RETRY_AFTER::equalsIgnoreCase);
        }

        boolean isTooManyRequests() {
            return status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS);
        }

        /** A refusal short of the site's check. */
        boolean isBlock() {
            if (isCheck()) {
                return false;
            }
            return isTooManyRequests()
                    || status.isSameCodeAs(HttpStatus.FORBIDDEN)
                    || status.value() == BLOCKED_BY_LINKEDIN
                    || containsCaptcha(body)
                    || redirectsToLogin();
        }

        private boolean redirectsToLogin() {
            URI target = location;
            if (!status.is3xxRedirection() || target == null) {
                return false;
            }
            String path = target.getPath();
            return path != null && LOGIN_PATHS.stream().anyMatch(path::startsWith);
        }
    }
}
