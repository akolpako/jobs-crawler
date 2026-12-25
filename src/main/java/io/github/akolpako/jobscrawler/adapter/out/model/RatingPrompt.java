package io.github.akolpako.jobscrawler.adapter.out.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * The texts of a rating call: the criteria for the system prompt and the batch for the message, in JSON with the
 * fields the agent reads in {@code evaluation_next_batch}, so that the one guide fits both. The earlier vacancies the
 * batch may repeat come along in short, in place of the call the agent makes to read them.
 */
final class RatingPrompt {

    /**
     * Follows the guide for a model that thinks only to rate: thinking about "plainly" and "in doubt", it took a fact
     * told in other words than the rule's for a doubt and rated the vacancy.
     */
    static final String PLAIN_BREACH = "On the hard rules: a fact the text states that amounts to what a rule's `fail` "
            + "describes is a plain breach, also when the text tells it in other words, in another language or in "
            + "passing (an engagement with a stated end is a temporary one, whatever it is called). It is a doubt only "
            + "when the text leaves the fact itself open, not when its words differ from the rule's.";

    private RatingPrompt() {}

    static String criteria(RatingCall call, JsonMapper json) {
        Criteria criteria = call.batch().criteria().criteria();
        return "The criteria of the user, version " + call.batch().criteria().version() + ":\n"
                + json.writeValueAsString(new CriteriaJson(
                        criteria.plus().stream().map(RuleJson::from).toList(),
                        criteria.minus().stream().map(RuleJson::from).toList(),
                        criteria.hardRules().stream().map(HardRuleJson::from).toList(),
                        ScoringJson.from(criteria),
                        criteria.notes()))
                + "\n\n" + ownTextsIn(call.language());
    }

    /** The last words of the criteria of an evaluation call: which language the model writes in. */
    static String ownTextsIn(MainLanguage language) {
        return "The user's language: " + language.englishName() + " (" + language.key()
                + "). Write your own texts in it, not in the language of a vacancy (attrs.language) or of a web page; "
                + "quotes stay in the language of the text.";
    }

    static String batch(RatingCall call, JsonMapper json) {
        LocalDate today = call.today();
        return "Today is " + today
                + ". The batch to rate. Decide for every vacancy first and say it in verdict: "
                + "\"reject\" when it plainly fails a hard rule, with the rule and the quote in reject, else \"rate\" "
                + "with reject null. A rejection told only in the summary does not count. In every rating put "
                + "the numbers of the pluses and minuses that apply into plus and "
                + "minus, [] when none does: only these make the score. A number goes there first: plusFound, "
                + "minusFound and minusQuotes only add to it, and a rule that does not apply gets no entry. Give "
                + "minusQuotes one entry for every number in minus: a quote copied from the text, or an empty quote "
                + "when the text does not show the minus in words; never make a quote up. Every rating has a summary of one "
                + "line, never empty. Then call "
                + ModelEvaluation.SUBMIT_RATING + ".\n"
                + json.writeValueAsString(new BatchJson(
                        call.batch().vacancies().stream()
                                .map(vacancy ->
                                        VacancyJson.from(vacancy, call.batch().placesOf(vacancy)))
                                .toList(),
                        call.batch().companies().stream()
                                .map(company -> CompanyJson.from(company, today))
                                .toList(),
                        call.duplicates().stream().map(EarlierJson::from).toList()));
    }

    private record CriteriaJson(
            List<RuleJson> plus,
            List<RuleJson> minus,
            List<HardRuleJson> hardRules,
            ScoringJson scoring,
            String notes) {}

    private record RuleJson(int n, String text, int weight) {

        static RuleJson from(Criteria.Rule rule) {
            return new RuleJson(rule.n(), rule.text(), rule.weight());
        }
    }

    private record HardRuleJson(
            String key,
            String label,
            @Nullable String fail,
            @Nullable String unclear,
            @Nullable String pass) {

        static HardRuleJson from(Criteria.HardRule rule) {
            return new HardRuleJson(rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass());
        }
    }

    private record ScoringJson(String rule, int lowest, int highest, List<BandJson> bands) {

        static ScoringJson from(Criteria criteria) {
            return new ScoringJson(
                    "raw = the sum of the weights of the marked pluses and minuses; "
                            + "score = round(100 * (raw - lowest) / (highest - lowest)); the band follows the score",
                    criteria.lowest(),
                    criteria.highest(),
                    Arrays.stream(Band.values())
                            .map(band -> new BandJson(band.key(), band.from(), band.to()))
                            .toList());
        }
    }

    private record BandJson(String band, int from, int to) {}

    private record BatchJson(List<VacancyJson> vacancies, List<CompanyJson> companies, List<EarlierJson> earlier) {}

    private record VacancyJson(
            String id,
            @Nullable String company,
            @Nullable String companyId,
            String role,
            @Nullable String city,
            @JsonUnwrapped PromptPlaces location,
            @Nullable LocalDate postedAt,
            AttrsJson attrs,
            List<MarkJson> marks,
            @Nullable String text,
            @Nullable DuplicateJson duplicateOf) {

        static VacancyJson from(Vacancy vacancy, CityPlaces cityPlaces) {
            DuplicateLink link = vacancy.duplicateOf();
            return new VacancyJson(
                    Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                    vacancy.company(),
                    vacancy.companyId(),
                    vacancy.role(),
                    cityPlaces.judgedCity(vacancy.city()),
                    PromptPlaces.from(cityPlaces),
                    vacancy.postedAt(),
                    AttrsJson.from(vacancy.attrs()),
                    vacancy.evaluation().marks().stream()
                            .map(mark -> new MarkJson(mark.key(), mark.text()))
                            .toList(),
                    vacancy.text(),
                    link == null
                            ? null
                            : new DuplicateJson(
                                    link.vacancyId(),
                                    link.similarity(),
                                    link.kind().name().toLowerCase(Locale.ROOT)));
        }
    }

    private record MarkJson(String key, @Nullable String text) {}

    private record DuplicateJson(String vacancyId, double similarity, String kind) {}

    private record AttrsJson(
            @Nullable Integer salaryFrom,
            @Nullable Integer salaryTo,
            @Nullable String currency,
            @Nullable String language,
            @Nullable String workplace,
            @Nullable String employmentType) {

        static AttrsJson from(Attrs attrs) {
            return new AttrsJson(
                    attrs.salaryFrom(),
                    attrs.salaryTo(),
                    attrs.currency(),
                    attrs.language(),
                    attrs.workplace(),
                    attrs.employmentType());
        }
    }

    private record CompanyJson(
            String id,
            String name,
            List<String> aliases,
            boolean watch,
            String interviewStyle,
            List<RedFlagJson> redFlags,
            @Nullable RatingJson rating,
            @Nullable BriefJson shortBrief) {

        static CompanyJson from(Company company, LocalDate today) {
            Company.EmployerRating rating = company.rating();
            Company.Brief brief = company.brief().shortBrief();
            return new CompanyJson(
                    Objects.requireNonNull(company.id(), "stored company has no id"),
                    company.name(),
                    company.aliases(),
                    company.watched(),
                    company.interviewStyle().name().toLowerCase(Locale.ROOT),
                    company.redFlags().stream()
                            .map(flag -> new RedFlagJson(flag.fact(), flag.source(), flag.date(), flag.recent(today)))
                            .toList(),
                    rating == null ? null : new RatingJson(rating.value(), rating.reviews(), rating.source()),
                    brief == null ? null : new BriefJson(brief.text(), brief.checkedAt()));
        }
    }

    /** @param recent younger than 12 months today: a minus of the criteria when they have one */
    private record RedFlagJson(String fact, String source, YearMonth date, boolean recent) {}

    private record RatingJson(double value, @Nullable Integer reviews, String source) {}

    private record BriefJson(String text, LocalDate checkedAt) {}

    private record EarlierJson(
            String id, String role, @Nullable String company, String status) {

        static EarlierJson from(Vacancy vacancy) {
            return new EarlierJson(
                    Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                    vacancy.role(),
                    vacancy.company(),
                    vacancy.status().name().toLowerCase(Locale.ROOT));
        }
    }
}
