package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;

/** The main language of the installation, read from the stored settings at every call. */
public interface MainLanguageQuery {

    /** The language of the stored settings; {@link MainLanguage#EN} while none are stored. */
    MainLanguage mainLanguage();
}
