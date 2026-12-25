package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.model.anthropic.LiveAnthropic;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CardCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.json.JsonMapper;

class CardCheckRegressionTest {

    private static final String CARDS = "card.check.cards";
    private static final String KEY = "CARD_CHECK_KEY";
    private static final String PASSED = "passed";
    private static final String REJECTED = "rejected";
    private static final String UNJUDGED = "UNJUDGED";
    private static final int ENOUGH_REJECTED = 25;
    private static final long SEED = 68;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ModelTable PRICES = ModelTableFixture.create().build();

    @EnabledIfSystemProperty(named = CARDS, matches = ".+")
    @Test
    void screenCards_labelledCards_rejectsNoPassedOneAndEnoughFilteredOnes() {
        Path file = Path.of(System.getProperty(CARDS, ""));
        LabelledSet set = JSON.readValue(file.toFile(), LabelledSet.class);

        Outcome outcome = run(set);
        JSON.writerWithDefaultPrettyPrinter()
                .writeValue(file.resolveSibling("results.json").toFile(), outcome);

        assertThat(outcome.rejectedAmong(PASSED)).as(outcome.summary()).isZero();
        assertThat(outcome.rejectedAmong(REJECTED)).as(outcome.summary()).isGreaterThanOrEqualTo(ENOUGH_REJECTED);
    }

    private static Outcome run(LabelledSet set) {
        CriteriaVersion criteria = set.criteria().firstVersion();
        ModelEvaluation evaluation =
                new ModelEvaluation(new ProviderClients(List.of(LiveAnthropic.client(JSON))), JSON);
        ModelTarget target = new ModelTarget(
                ProviderKind.ANTHROPIC,
                ProviderAccess.of(new ApiKey(Objects.requireNonNull(System.getenv(KEY), KEY))),
                ModelTableFixture.HAIKU,
                true);
        String guide = new EvaluationGuides().part(GuidePart.CARD_CHECK);
        Map<String, LabelledCard> byId = set.cards().stream()
                .collect(Collectors.toMap(LabelledCard::id, card -> card, (a, b) -> a, LinkedHashMap::new));
        List<Vacancy> cards =
                new ArrayList<>(set.cards().stream().map(LabelledCard::vacancy).toList());
        Collections.shuffle(cards, new Random(SEED));
        List<Result> results = new ArrayList<>();
        TokenUsage used = TokenUsage.NONE;
        int calls = (cards.size() + CardCall.MAX_CARDS - 1) / CardCall.MAX_CARDS;
        List<String> problems = new ArrayList<>();
        for (int index = 0; index < calls; index++) {
            List<Vacancy> batch =
                    cards.subList(index * CardCall.MAX_CARDS, Math.min(cards.size(), (index + 1) * CardCall.MAX_CARDS));
            CardReply reply = evaluation.screenCards(new CardCall(
                    target, guide, MainLanguage.EN, criteria, batch, Map.of(), List.of(), Duration.ofSeconds(60)));
            used = sum(used, reply.usage());
            if (reply instanceof CardReply.Answered answered) {
                problems.add("batch %d: %d of %d answered, stop %s"
                        .formatted(index, answered.verdicts().size(), batch.size(), answered.stopReason()));
                answered.verdicts().forEach(submission -> results.add(result(submission, byId, criteria.criteria())));
                answered.invalid().forEach(part -> problems.add(part.toString()));
            } else {
                problems.add(((CardReply.Malformed) reply).problem());
            }
        }
        BigDecimal cost = PRICES.costOf(PRICES.find(ModelTableFixture.HAIKU).orElseThrow(), used);
        return new Outcome(set.cards().size(), results, problems, used, cost);
    }

    private static Result result(CardSubmission submission, Map<String, LabelledCard> byId, Criteria criteria) {
        LabelledCard card = Objects.requireNonNull(byId.get(submission.vacancyId()), submission.vacancyId());
        return new Result(
                card.id(),
                card.outcome(),
                card.rules(),
                submission.verdict().answer().name(),
                checked(card, submission, criteria),
                submission.verdict().rules(),
                submission.role());
    }

    private static String checked(LabelledCard card, CardSubmission submission, Criteria criteria) {
        try {
            return CardCheck.checked(
                            card.vacancy(), submission.role(), submission.verdict(), criteria, CityPlaces.UNRECOGNISED)
                    .answer()
                    .name();
        } catch (InvalidValueException e) {
            return UNJUDGED;
        }
    }

    private static TokenUsage sum(TokenUsage a, TokenUsage b) {
        return new TokenUsage(
                a.input() + b.input(),
                a.output() + b.output(),
                a.cacheWrite() + b.cacheWrite(),
                a.cacheRead() + b.cacheRead(),
                a.webSearches() + b.webSearches());
    }

    private record Outcome(int cards, List<Result> results, List<String> problems, TokenUsage used, BigDecimal cost) {

        long rejectedAmong(String outcome) {
            return results.stream()
                    .filter(result -> result.outcome().equals(outcome))
                    .filter(result -> result.checked().equals(CardVerdict.Answer.REJECT.name()))
                    .count();
        }

        String summary() {
            Map<String, Map<String, Long>> counts = results.stream()
                    .collect(Collectors.groupingBy(
                            Result::outcome, Collectors.groupingBy(Result::checked, Collectors.counting())));
            long downgraded = IntStream.range(0, results.size())
                    .filter(index -> results.get(index).answer().equals(CardVerdict.Answer.REJECT.name())
                            && !results.get(index).checked().equals(CardVerdict.Answer.REJECT.name()))
                    .count();
            return "cards %d, answered %d, by outcome %s, rejects turned later %d, problems %s, usage %s, cost %s USD"
                    .formatted(cards, results.size(), counts, downgraded, problems, used, cost);
        }
    }

    private record Result(
            String id,
            String outcome,
            List<String> labelledRules,
            String answer,
            String checked,
            List<RuleBreach> rules,
            String role) {}

    private record LabelledSet(LabelledCriteria criteria, List<LabelledCard> cards) {}

    private record LabelledCriteria(int version, List<Criteria.HardRule> hardRules, String notes) {

        CriteriaVersion firstVersion() {
            return CriteriaFixture.create()
                    .withHardRules(hardRules.toArray(Criteria.HardRule[]::new))
                    .withNotes(notes)
                    .firstVersion(Instant.EPOCH);
        }
    }

    private record LabelledCard(
            String id,
            String role,
            @Nullable String company,
            @Nullable String city,
            @Nullable LocalDate postedAt,
            Attrs attrs,
            String outcome,
            List<String> rules) {

        Vacancy vacancy() {
            return VacancyFixture.create()
                    .withId(id)
                    .withRole(role)
                    .withCompany(null, company)
                    .withCity(city)
                    .withPostedAt(postedAt)
                    .withAttrs(attrs)
                    .discovered()
                    .build();
        }
    }
}
