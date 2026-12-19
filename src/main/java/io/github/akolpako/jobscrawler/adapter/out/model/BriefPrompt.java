package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/** The message of a brief call: the company alone, nothing of the user or of the vacancies. */
final class BriefPrompt {

    private BriefPrompt() {}

    static String company(BriefCall call, JsonMapper json) {
        String language = call.language().englishName();
        return "Write the short brief of this company, searching the web, then call " + ModelEvaluation.SAVE_BRIEF
                + ". Write the brief and its findings in " + language + " ("
                + call.language().key()
                + "), the user's language, not in that of the web pages: retell in " + language
                + " what a page in another language says.\n"
                + json.writeValueAsString(new CompanyJson(call.company(), call.aliases(), call.city()));
    }

    private record CompanyJson(
            String name, List<String> aliases, @Nullable String city) {}
}
