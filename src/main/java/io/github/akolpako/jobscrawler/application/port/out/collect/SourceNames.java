package io.github.akolpako.jobscrawler.application.port.out.collect;

/** How a refusal names a source to the user: by the name the interface shows, never by the id. */
public interface SourceNames {

    /** The id itself for a source this server has no name for. */
    String name(String source);
}
