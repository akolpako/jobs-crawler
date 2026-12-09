package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Word lists of the title filter. */
public record TitleRulesRequest(
        @Nullable List<String> pass,
        @Nullable List<String> fail,
        @Nullable List<String> overrides) {

    public TitleRules toDomain() {
        return new TitleRules(
                Requests.required(pass, "titleRules.pass"),
                Requests.required(fail, "titleRules.fail"),
                Requests.required(overrides, "titleRules.overrides"));
    }
}
