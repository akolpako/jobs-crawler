package io.github.akolpako.jobscrawler.application.port.in.shared;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** The settings are not saved yet: no preset was loaded and no config archive imported. */
public class SettingsNotConfiguredException extends LocalizedException {

    public SettingsNotConfiguredException() {
        super(RequestRefusal.SETTINGS_NOT_CONFIGURED.with(), null);
    }
}
