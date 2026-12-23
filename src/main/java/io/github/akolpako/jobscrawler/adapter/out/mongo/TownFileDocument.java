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
 * @param id         the ISO 3166 code of the country
 * @param state      {@code loading}, {@code ready} or {@code failed}
 * @param at         when a download started, ended or failed
 * @param until      only while loading: when the download is taken for stopped
 * @param count      when ready: the towns; while loading: those of the outdated file it replaces
 * @param reason     only when failed
 * @param outdated   only when ready: the file has to be downloaded again; missing means it has not
 * @param replacedAt only while loading: when the outdated file it replaces was downloaded
 */
@Document(TownFileDocument.COLLECTION)
public record TownFileDocument(
        @Id String id,
        String state,
        Instant at,
        @Nullable Instant until,
        @Nullable Integer count,
        @Nullable String reason,
        @Nullable Boolean outdated,
        @Nullable Instant replacedAt,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "town_files";

    public static TownFileDocument from(TownFile file) {
        String id = file.country();
        return switch (file.state()) {
            case TownFile.State.Loading loading -> loading(id, loading, file.version());
            case TownFile.State.Ready ready ->
                new TownFileDocument(
                        id,
                        "ready",
                        ready.at(),
                        null,
                        ready.count(),
                        null,
                        ready.outdated() ? true : null,
                        null,
                        file.version());
            case TownFile.State.Failed failed ->
                new TownFileDocument(
                        id, "failed", failed.at(), null, null, failed.reason(), null, null, file.version());
        };
    }

    private static TownFileDocument loading(String id, TownFile.State.Loading loading, @Nullable Long version) {
        TownFile.State.Ready replaced = loading.replaced();
        return new TownFileDocument(
                id,
                "loading",
                loading.since(),
                loading.until(),
                replaced == null ? null : replaced.count(),
                null,
                null,
                replaced == null ? null : replaced.at(),
                version);
    }

    public TownFile toDomain() {
        Objects.requireNonNull(at, "at of the town file " + id);
        TownFile.State parsed = switch (state) {
            case "loading" ->
                new TownFile.State.Loading(at, Objects.requireNonNull(until, "until of " + id), replaced());
            case "ready" ->
                new TownFile.State.Ready(
                        at, Objects.requireNonNull(count, "count of " + id), Boolean.TRUE.equals(outdated));
            case "failed" -> new TownFile.State.Failed(at, Objects.requireNonNull(reason, "reason of " + id));
            default -> throw new IllegalStateException("Town file " + id + " has an unknown state " + state);
        };
        return new TownFile(id, parsed, version);
    }

    private TownFile.State.@Nullable Ready replaced() {
        return replacedAt == null
                ? null
                : new TownFile.State.Ready(replacedAt, Objects.requireNonNull(count, "count of " + id), true);
    }
}
