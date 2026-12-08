package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import java.util.List;

/** Word lists of the title filter. */
public record TitleRulesBody(List<String> pass, List<String> fail, List<String> overrides) {

    static TitleRulesBody from(TitleRules rules) {
        return new TitleRulesBody(rules.pass(), rules.fail(), rules.overrides());
    }
}
