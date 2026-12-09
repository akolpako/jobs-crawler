package io.github.akolpako.jobscrawler.application.port.out.collect;

import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * One job site. Each call is a single request to the site: pauses between requests, retries and budgets are
 * the caller's job. The one exception is {@link #fetchText}, which may also ask the employer's site for the posting
 * when the source has no text of its own: that host is not the source's, so it costs the source no budget.
 *
 * <p>A site is added by an adapter alone: a Spring bean implementing this port in its own package under
 * {@code adapter/out/source}. The collector, the settings and the UI find it through the beans; on startup the
 * server stores its {@link #defaultConfig()} when the database has no config for it.
 */
public interface VacancySource {

    /** Source id, the same as {@link io.github.akolpako.jobscrawler.domain.config.SourceConfig#id()}. */
    String id();

    /**
     * The countries the site covers, as ISO 3166 codes: a site of one country searches only there, so a search needs
     * no location to stay in it.
     *
     * @return empty for a site of the whole world
     */
    Set<String> countries();

    /** Name, letter and colour of the source in the UI. */
    SourceBadge badge();

    /**
     * The page of the site's terms of use, linked where the user chooses the sites. An adapter declares it only once
     * the owner has read the terms at that address.
     *
     * @return empty when the adapter declares none
     */
    default Optional<URI> termsUrl() {
        return Optional.empty();
    }

    /**
     * Why the site cannot search in a location, before anything is sent: the settings refuse such a location and a
     * collection skips its searches. A search without a location searches the whole country of the site and is
     * never asked about.
     *
     * @param location {@link io.github.akolpako.jobscrawler.domain.config.SearchQuery#location()} as the user wrote it
     * @return empty when the site can search there, as by default
     */
    default Optional<Message> locationRefusal(String location) {
        return Optional.empty();
    }

    /**
     * What the server stores for this source when the database has no config for it: switched off, with searches
     * and limits the user starts from.
     *
     * @return a config with this source's {@link #id()}, {@code enabled} false and no version
     */
    SourceConfig defaultConfig();

    /**
     * The source for the requests of one collection run. A site that sets cookies for a guest keeps them in the
     * session it returns, for that run only; the next run starts a new session. By default nothing is kept.
     */
    default VacancySource session() {
        return this;
    }

    /**
     * The attempts this session has sent so far, in the order sent, for the record of its run. A site whose refusals
     * are still being learned keeps them; by default nothing is kept.
     */
    default List<SourceRequest> journal() {
        return List.of();
    }

    /**
     * Reads one page of search results, newest first.
     *
     * @param period how far back the search looks; a site that lists every open posting ignores it
     * @param page   zero-based page number
     * @throws SourceBlockedException     when the site refuses automated access
     * @throws SourceThrottledException   when the site shows a check instead of the answer; worth a repeat after a wait
     * @throws SourceUnavailableException when the site fails or does not answer in time; worth a retry
     * @throws SourceException            when the request or the response is invalid
     */
    SearchPage search(SearchQuery query, Duration period, int page);

    /**
     * Downloads the posting's plain text, without markup, and the facts that the site gives only with the text.
     *
     * @param externalId {@link io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard#externalId()}
     * @throws VacancyNotFoundException   when the site no longer has the vacancy or marks it taken down
     * @throws SourceBlockedException     when the site refuses automated access
     * @throws SourceThrottledException   when the site shows a check instead of the answer; worth a repeat after a wait
     * @throws SourceUnavailableException when the site fails or does not answer in time; worth a retry
     * @throws SourceException            when the request or the response is invalid
     */
    PostingText fetchText(String externalId);

    /**
     * Asks the site whether the posting is still open.
     *
     * @param externalId {@link io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard#externalId()}
     * @return {@code false} when the employer took it down
     * @throws SourceBlockedException     when the site refuses automated access
     * @throws SourceThrottledException   when the site shows a check instead of the answer; worth a repeat after a wait
     * @throws SourceUnavailableException when the site fails or does not answer in time; worth a retry
     * @throws SourceException            when the request or the response is invalid
     */
    boolean isOpen(String externalId);
}
