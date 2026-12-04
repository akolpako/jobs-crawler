package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/**
 * A request asks to collect from a source, or to change one, that this server has no adapter for. Such a config is
 * shown and kept, but the collector skips it and it cannot be changed.
 */
public class SourceWithoutAdapterException extends LocalizedException {

    public SourceWithoutAdapterException(String source) {
        super(RequestRefusal.SOURCE_WITHOUT_ADAPTER.with(source), null);
    }
}
