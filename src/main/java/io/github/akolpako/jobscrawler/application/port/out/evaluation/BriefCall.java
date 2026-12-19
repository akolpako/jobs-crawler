package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One call for the short brief of a company, with a web search. It carries what is known of the company and nothing
 * of the user or of the vacancies: what the model reads on a web page cannot carry the criteria, such as the user's
 * salary, into the queries a search engine gets.
 *
 * @param guide       how to write a brief, the same text the agent reads
 * @param aliases     other names of the company
 * @param city        where its vacancy is; {@code null} when the vacancies do not say
 * @param corrections the earlier briefs of this company the server did not take, oldest first; a call with one of
 *                    them makes no search
 */
public record BriefCall(
        ModelTarget target,
        String guide,
        MainLanguage language,
        String company,
        List<String> aliases,
        @Nullable String city,
        List<ModelCorrection> corrections) {

    public BriefCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(company, "company");
        aliases = List.copyOf(aliases);
        corrections = List.copyOf(corrections);
    }
}
