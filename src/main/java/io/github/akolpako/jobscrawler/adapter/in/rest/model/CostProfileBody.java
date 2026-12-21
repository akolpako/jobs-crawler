package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.domain.model.CostProfile;

/**
 * How many units of each step the estimate counts: vacancies filtered, rated and translated, briefs written.
 *
 * @param briefs      briefs of a first run, when no company has one yet
 * @param laterBriefs briefs of a later run, only of companies new to the installation
 */
record CostProfileBody(int vacancies, int rated, int briefs, int laterBriefs, int translated) {

    static CostProfileBody from(CostProfile profile) {
        return new CostProfileBody(
                profile.vacancies(), profile.rated(), profile.briefs(), profile.laterBriefs(), profile.translated());
    }
}
