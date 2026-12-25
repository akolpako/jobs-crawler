package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEntry;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A place of the tree.
 *
 * @param spellings the spellings resolved to it
 * @param heldBy    what keeps it from being deleted; for a city with the name of its region, what keeps the two
 * @param towns     where the file of a country's towns stands; {@code null} for a country without a file and for any
 *                  other place
 */
record PlaceEntryResponse(
        PlaceResponse place,
        List<SpellingBody> spellings,
        HeldByBody heldBy,
        @Nullable TownsBody towns) {

    static PlaceEntryResponse from(PlaceEntry entry) {
        TownFile.State towns = entry.towns();
        return new PlaceEntryResponse(
                PlaceResponse.from(entry.place()),
                entry.spellings().stream().map(SpellingBody::from).toList(),
                HeldByBody.from(entry.heldBy()),
                towns == null ? null : TownsBody.from(towns));
    }
}
