package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.domain.model.CostProfile;

/** How many units of each step the estimate counts: vacancies filtered, rated and translated, briefs written. */
record CostProfileBody(int vacancies, int rated, int briefs, int translated) {

    static CostProfileBody from(CostProfile profile) {
        return new CostProfileBody(profile.vacancies(), profile.rated(), profile.briefs(), profile.translated());
    }
}
