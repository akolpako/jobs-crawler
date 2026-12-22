package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionClaim;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * The texts of a check of rejections: the notes of the user and, in the message, the rejected vacancies as the filter
 * read them with one claim per failed rule. The other rules are not sent: the model weighs one rule at a time.
 */
final class FilterCheckPrompt {

    private FilterCheckPrompt() {}

    static String notes(RejectionCheckCall call, JsonMapper json) {
        return "The notes of the user on the criteria:\n"
                + json.writeValueAsString(
                        new NotesJson(call.batch().criteria().criteria().notes()));
    }

    static String claims(RejectionCheckCall call, JsonMapper json) {
        Batch batch = call.batch();
        Set<String> rejected =
                call.claims().stream().map(RejectionClaim::vacancyId).collect(Collectors.toUnmodifiableSet());
        return "The claims to check. Answer every claim, then call " + ModelEvaluation.SUBMIT_FILTER_CHECK + ".\n"
                + json.writeValueAsString(new CheckJson(
                        batch.vacancies().stream()
                                .map(vacancy -> FilterPrompt.VacancyJson.from(vacancy, batch.placesOf(vacancy)))
                                .filter(vacancy -> rejected.contains(vacancy.id()))
                                .toList(),
                        call.claims().stream().map(ClaimJson::from).toList()));
    }

    private record NotesJson(String notes) {}

    private record CheckJson(List<FilterPrompt.VacancyJson> vacancies, List<ClaimJson> claims) {}

    private record ClaimJson(String claim, String vacancyId, RuleJson rule, String quote) {

        static ClaimJson from(RejectionClaim claim) {
            return new ClaimJson(claim.id(), claim.vacancyId(), RuleJson.from(claim.rule()), claim.quote());
        }
    }

    private record RuleJson(
            String label,
            @Nullable String fail,
            @Nullable String unclear,
            @Nullable String pass) {

        static RuleJson from(Criteria.HardRule rule) {
            return new RuleJson(rule.label(), rule.fail(), rule.unclear(), rule.pass());
        }
    }
}
