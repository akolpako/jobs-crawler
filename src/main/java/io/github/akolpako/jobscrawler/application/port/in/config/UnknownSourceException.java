package io.github.akolpako.jobscrawler.application.port.in.config;

/** A request names a source that has no configuration. */
public class UnknownSourceException extends RuntimeException {

    public UnknownSourceException(String source) {
        super("Unknown source '" + source + "'");
    }
}
