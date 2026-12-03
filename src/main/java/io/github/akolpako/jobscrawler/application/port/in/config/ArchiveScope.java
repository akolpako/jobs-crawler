package io.github.akolpako.jobscrawler.application.port.in.config;

import java.util.Arrays;
import java.util.Optional;

/** What an archive holds: the configuration a user shares, or the whole database. */
public enum ArchiveScope {
    CONFIG("config"),
    FULL("full");

    private final String key;

    ArchiveScope(String key) {
        this.key = key;
    }

    /** As the manifest and the export parameter write it. */
    public String key() {
        return key;
    }

    /** Empty for a scope this server does not know. */
    public static Optional<ArchiveScope> of(String key) {
        return Arrays.stream(values()).filter(scope -> scope.key.equals(key)).findFirst();
    }
}
