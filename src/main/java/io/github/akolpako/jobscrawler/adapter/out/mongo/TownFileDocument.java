package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Where the file of a country's towns stands, flat.
 *
 * @param id     the ISO 3166 code of the country
 * @param state  {@code loading}, {@code ready} or {@code failed}
 * @param at     when a download started, ended or failed
 * @param until  only while loading: when the download is taken for stopped
 * @param count  only when ready
 * @param reason only when failed
 */
@Document(TownFileDocument.COLLECTION)
public record TownFileDocument(
        @Id String id,
        String state,
        Instant at,
        @Nullable Instant until,
        @Nullable Integer count,
        @Nullable String reason,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "town_files";

    public static TownFileDocument from(TownFile file) {
        String id = file.country();
        return switch (file.state()) {
            case TownFile.State.Loading loading ->
                new TownFileDocument(id, "loading", loading.since(), loading.until(), null, null, file.version());
            case TownFile.State.Ready ready ->
                new TownFileDocument(id, "ready", ready.at(), null, ready.count(), null, file.version());
            case TownFile.State.Failed failed ->
                new TownFileDocument(id, "failed", failed.at(), null, null, failed.reason(), file.version());
        };
    }

    public TownFile toDomain() {
        Objects.requireNonNull(at, "at of the town file " + id);
        TownFile.State parsed = switch (state) {
            case "loading" -> new TownFile.State.Loading(at, Objects.requireNonNull(until, "until of " + id));
            case "ready" -> new TownFile.State.Ready(at, Objects.requireNonNull(count, "count of " + id));
            case "failed" -> new TownFile.State.Failed(at, Objects.requireNonNull(reason, "reason of " + id));
            default -> throw new IllegalStateException("Town file " + id + " has an unknown state " + state);
        };
        return new TownFile(id, parsed, version);
    }
}
