package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.domain.config.TitleRulesChange;

/**
 * @param returns stored titles the saved rules drop and the changed ones let through
 * @param rejects stored titles the saved rules let through and the changed ones drop
 */
record TitleRulesChangeResponse(int returns, int rejects) {

    static TitleRulesChangeResponse from(TitleRulesChange change) {
        return new TitleRulesChangeResponse(change.returns(), change.rejects());
    }
}
