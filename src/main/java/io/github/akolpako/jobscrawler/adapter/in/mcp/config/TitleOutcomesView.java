package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import io.github.akolpako.jobscrawler.domain.config.TitleOutcomes;

/** @param unrated neither rated in a band nor filtered by a hard rule */
record TitleOutcomesView(int green, int yellow, int red, int filtered, int unrated) {

    static TitleOutcomesView from(TitleOutcomes outcomes) {
        return new TitleOutcomesView(
                outcomes.green(), outcomes.yellow(), outcomes.red(), outcomes.filtered(), outcomes.unrated());
    }
}
