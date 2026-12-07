package io.github.akolpako.jobscrawler.domain.run;

/** What a request of a collection run asked the site for. */
public enum RequestEndpoint {
    /** A page of search results. */
    SEARCH,
    /** The page of one posting: its text or whether it is still open. */
    POSTING
}
