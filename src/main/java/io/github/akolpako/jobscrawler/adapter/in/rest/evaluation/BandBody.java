package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import java.util.Arrays;
import java.util.List;

/** A band of the score with its bounds, as the UI names and colours it. */
record BandBody(@KeysOf(Band.class) String key, String label, int from, int to) {

    static List<BandBody> all() {
        return Arrays.stream(Band.values())
                .map(band -> new BandBody(band.key(), band.label(), band.from(), band.to()))
                .toList();
    }
}
