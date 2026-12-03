package io.github.akolpako.jobscrawler.application.port.in.shared;

/** The settings are not saved yet: no preset was loaded and no config archive imported. */
public class SettingsNotConfiguredException extends IllegalStateException {

    public SettingsNotConfiguredException() {
        super("Settings are not configured: load a preset or import a config archive first");
    }
}
