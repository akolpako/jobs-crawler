package io.github.akolpako.jobscrawler.application.port.in.config;

/**
 * A request asks to collect from a source, or to change one, that this server has no adapter for. Such a config is
 * shown and kept, but the collector skips it and it cannot be changed.
 */
public class SourceWithoutAdapterException extends RuntimeException {

    public SourceWithoutAdapterException(String source) {
        super("Source '" + source + "' has no adapter in this server");
    }
}
