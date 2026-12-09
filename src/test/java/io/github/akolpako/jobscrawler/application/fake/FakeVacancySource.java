package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A job site with fixed search results and texts. Requests are logged as {@code search <keywords> <page>} (with
 * {@code @<location>} after the keywords when the search has one),
 * {@code text <externalId>} and {@code open <externalId>}, the period of each search apart; {@link #failOn} makes a
 * request throw before it succeeds.
 * A vacancy is open while the site has its text and it is not {@link #withClosed closed}.
 */
public final class FakeVacancySource implements VacancySource {

    private final String id;
    private final Map<String, List<List<VacancyCard>>> pages = new HashMap<>();
    private final Map<String, PostingText> texts = new HashMap<>();
    private final Set<String> closed = new HashSet<>();
    private final Map<String, Deque<RuntimeException>> failures = new HashMap<>();
    private final List<String> requests = new ArrayList<>();
    private final List<Duration> searchPeriods = new ArrayList<>();
    private int sessions;
    private List<SourceRequest> journal = List.of();
    private Set<String> countries = Set.of();
    private Optional<URI> termsUrl = Optional.empty();
    private final Set<String> refusedLocations = new HashSet<>();

    public FakeVacancySource(String id) {
        this.id = id;
    }

    /** Counts the sessions started; the requests of every session reach this same site. */
    @Override
    public VacancySource session() {
        sessions++;
        return this;
    }

    /** How many collection runs asked for a session of their own. */
    public int sessions() {
        return sessions;
    }

    /** Search results of one query; the last page given is the last one. */
    @SafeVarargs
    public final FakeVacancySource withPages(String keywords, List<VacancyCard>... results) {
        pages.put(keywords, List.of(results));
        return this;
    }

    /** Search results of one query as a list of pages; the last page given is the last one. */
    public FakeVacancySource withResultPages(String keywords, List<List<VacancyCard>> results) {
        pages.put(keywords, List.copyOf(results));
        return this;
    }

    public FakeVacancySource withText(String externalId, String text) {
        return withText(externalId, text, Attrs.NONE);
    }

    /** A text that comes with facts the search card does not have. */
    public FakeVacancySource withText(String externalId, String text, Attrs attrs) {
        texts.put(externalId, new PostingText(text, attrs));
        return this;
    }

    /** The site still answers for the vacancy but marks it taken down. */
    /** The posting's text shows the employer's logo. */
    public FakeVacancySource withTextAndLogo(String externalId, String text, String logoUrl) {
        texts.put(externalId, new PostingText(text, Attrs.NONE, logoUrl));
        return this;
    }

    public FakeVacancySource withClosed(String externalId) {
        closed.add(externalId);
        return this;
    }

    /** The journal every session reports, as a site that keeps one would after its requests. */
    public FakeVacancySource withJournal(SourceRequest... requests) {
        this.journal = List.of(requests);
        return this;
    }

    @Override
    public List<SourceRequest> journal() {
        return journal;
    }

    /** The next calls of {@code request} throw these errors in turn, the calls after them succeed. */
    public FakeVacancySource failOn(String request, RuntimeException... errors) {
        failures.computeIfAbsent(request, key -> new ArrayDeque<>()).addAll(Arrays.asList(errors));
        return this;
    }

    public List<String> requests() {
        return List.copyOf(requests);
    }

    /** How far back each search looked, in the order of the searches. */
    public List<Duration> searchPeriods() {
        return List.copyOf(searchPeriods);
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Set<String> countries() {
        return countries;
    }

    /** A site of these countries; by default one of the whole world. */
    public FakeVacancySource withCountries(String... codes) {
        countries = Set.of(codes);
        return this;
    }

    @Override
    public Optional<URI> termsUrl() {
        return termsUrl;
    }

    /** A site whose terms of use are at this page; by default it declares none. */
    public FakeVacancySource withTermsUrl(String url) {
        termsUrl = Optional.of(URI.create(url));
        return this;
    }

    @Override
    public Optional<Message> locationRefusal(String location) {
        return refusedLocations.contains(location) ? Optional.of(refusal(location)) : Optional.empty();
    }

    /** A site that cannot search in these locations; by default it searches anywhere. */
    public FakeVacancySource withRefusedLocations(String... locations) {
        refusedLocations.addAll(List.of(locations));
        return this;
    }

    /**
     * What the site says about a location it refuses. The text is borrowed from the refusal of an unknown place
     * ("No place {0}"), because a template exists only for the refusals of real adapters.
     */
    public static Message refusal(String location) {
        MessageKey key = () -> "config.unknown_place";
        return key.with(location);
    }

    @Override
    public SourceBadge badge() {
        return new SourceBadge(id + " site", id.substring(0, 1).toUpperCase(java.util.Locale.ROOT), "#123456");
    }

    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        searchPeriods.add(period);
        String location = query.location();
        request("search " + query.keywords() + (location == null ? "" : "@" + location) + " " + page);
        List<List<VacancyCard>> results = pages.getOrDefault(query.keywords(), List.of());
        if (page >= results.size()) {
            return new SearchPage(List.of(), true);
        }
        return new SearchPage(results.get(page), page == results.size() - 1);
    }

    /** Off, without keywords, with the limits of a fresh adapter. */
    @Override
    public SourceConfig defaultConfig() {
        return SourceConfig.unsaved(id, false, List.of(), List.of(), new SourceLimits(30, 100, 1000, 60, 200));
    }

    @Override
    public PostingText fetchText(String externalId) {
        request("text " + externalId);
        PostingText text = texts.get(externalId);
        if (text == null || closed.contains(externalId)) {
            throw new VacancyNotFoundException(id + " text " + externalId + ": 404");
        }
        return text;
    }

    @Override
    public boolean isOpen(String externalId) {
        request("open " + externalId);
        return texts.containsKey(externalId) && !closed.contains(externalId);
    }

    private void request(String request) {
        requests.add(request);
        Deque<RuntimeException> queued = failures.get(request);
        if (queued != null && !queued.isEmpty()) {
            throw queued.removeFirst();
        }
    }
}
