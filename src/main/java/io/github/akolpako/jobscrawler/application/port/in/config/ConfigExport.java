package io.github.akolpako.jobscrawler.application.port.in.config;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;

/**
 * A {@code config} archive ready to be packed: the files of the unpacked archive, which a preset directory holds.
 *
 * @param files contents by file name, {@code manifest.json} first
 */
public record ConfigExport(Instant exportedAt, SequencedMap<String, String> files) {

    public ConfigExport {
        Objects.requireNonNull(exportedAt, "exportedAt");
        files = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(files));
    }
}
