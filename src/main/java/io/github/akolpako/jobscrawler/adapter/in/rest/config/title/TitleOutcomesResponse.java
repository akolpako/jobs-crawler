package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.domain.config.TitleOutcomes;

/** @param unrated neither rated in a band nor filtered by a hard rule */
record TitleOutcomesResponse(int green, int yellow, int red, int filtered, int unrated) {

    static TitleOutcomesResponse from(TitleOutcomes outcomes) {
        return new TitleOutcomesResponse(
                outcomes.green(), outcomes.yellow(), outcomes.red(), outcomes.filtered(), outcomes.unrated());
    }
}
