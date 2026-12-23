package io.github.akolpako.jobscrawler.application.collect;

/**
 * The user asked the collection to stop, so the run of the source sends nothing more and ends ok. Not a {@code
 * SourceException}: those are answers of the site, and some of them let the run go on.
 */
final class CollectionStoppedException extends RuntimeException {

    CollectionStoppedException() {
        super("The user stopped the collection");
    }
}
