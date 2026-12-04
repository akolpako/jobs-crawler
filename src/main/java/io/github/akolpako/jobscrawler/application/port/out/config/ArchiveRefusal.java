package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.domain.shared.Localized;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Why an archive or a preset cannot be read; the values name the file and, where it applies, the line. */
public enum ArchiveRefusal implements MessageKey {
    DIRECTORY_NOT_FOUND,
    FILE_NOT_FOUND,
    ONE_SETTINGS,
    ONE_CRITERIA,
    CONFIG_SCOPE,
    UNSUPPORTED_COLLECTIONS,
    UNKNOWN_COLLECTIONS,
    LINE,
    NOT_JSON_LINE,
    NOT_JSON,
    COUNT_MISMATCH,
    SOURCE_TWICE,
    COMPANY_TWICE,
    MANIFEST_NOT_FOUND,
    SCHEMA_VERSION,
    SCHEMA_TOO_NEW,
    SCOPE,
    COUNTS,
    COUNT,
    NO_ID,
    INDEX;

    @Override
    public String key() {
        return "archive." + name().toLowerCase(Locale.ROOT);
    }

    /** What a failed check of a document says: its message when it has a key, its English text otherwise. */
    public static Object reason(RuntimeException e) {
        if (e instanceof Localized localized) {
            return localized.message();
        }
        return String.valueOf(e.getMessage());
    }
}
