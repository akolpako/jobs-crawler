package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Where the file of a country's towns stands.
 *
 * @param state  {@code ready}, {@code loading} or {@code failed}
 * @param at     when it was downloaded, started downloading or failed
 * @param count  how many towns it has; only when ready
 * @param reason why it failed; only when failed
 */
record TownsBody(
        @KeysOf(values = {"ready", "loading", "failed"}) String state,
        Instant at,
        @Nullable Integer count,
        @Nullable String reason) {

    static TownsBody from(TownFile.State state) {
        return switch (state) {
            case TownFile.State.Ready ready -> new TownsBody("ready", ready.at(), ready.count(), null);
            case TownFile.State.Loading loading -> new TownsBody("loading", loading.since(), null, null);
            case TownFile.State.Failed failed -> new TownsBody("failed", failed.at(), null, failed.reason());
        };
    }
}
