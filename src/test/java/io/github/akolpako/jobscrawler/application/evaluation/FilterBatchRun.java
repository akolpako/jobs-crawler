package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel.Exchange;
import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.company.CompanyService;
import io.github.akolpako.jobscrawler.application.company.CompanyStores;
import io.github.akolpako.jobscrawler.application.company.TakenNames;
import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Breach;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Check;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Verdict;
import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyLogoStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCallJournal;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRefusalResets;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.TranslationService;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.run.ChosenModels;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One batch of made-up vacancies through the built-in filter of the server, on stores of its own in memory. Only the
 * model is outside.
 */
final class FilterBatchRun {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final LocalDate POSTED = LocalDate.parse("2026-12-01");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MutableClock clock = new MutableClock(NOW);
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final PipelineClock calendar = new PipelineClock(settings, clock);
    private final BuiltInJournal journal =
            new BuiltInJournal(runs, new FakeRefusalResets(), clock, new FakeModelCallJournal());

    private final Map<Town, String> cities = new EnumMap<>(Town.class);
    private final FilterRules rules;
    private final MeasuredModel model;

    FilterBatchRun(FilterRules rules, MeasuredModel model) {
        this.rules = rules;
        this.model = model;
    }

    /** The key, the models a run of the built-in evaluation chose, and what the table says of them. */
    record Access(ApiKey key, ChosenModels models, ModelTable table) {}

    /** @param failure why the filter ended early; empty when it went through the batch */
    record Result(List<FilterOutcome> outcomes, Optional<String> failure) {}

    Result filter(List<FilterCase> batch, Access access) {
        settings.replace(SettingsFixture.create().withLanguage(rules.language()).build());
        criteria.insert(CriteriaFixture.create()
                .withHardRules(rules.hardRules())
                .withNotes(rules.notes())
                .firstVersion(NOW));
        List<String> ids = batch.stream().map(this::stored).toList();
        Optional<String> failure = run(access);
        List<FilterOutcome> outcomes = new ArrayList<>();
        for (int i = 0; i < batch.size(); i++) {
            outcomes.add(outcome(batch.get(i), vacancies.get(ids.get(i))));
        }
        return new Result(List.copyOf(outcomes), failure);
    }

    private String stored(FilterCase vacancy) {
        Vacancy stored = StoredVacancies.store(
                vacancies,
                VacancyFixture.create()
                        .withRole(vacancy.role())
                        .withCompany(null, vacancy.company())
                        .withCity(vacancy.town().city())
                        .withPlaceIds(cities.computeIfAbsent(vacancy.town(), this::city))
                        .withPostedAt(POSTED)
                        .withAttrs(Attrs.NONE)
                        .withText(vacancy.text())
                        .fetched());
        return Objects.requireNonNull(stored.id());
    }

    /** @return the id of the stored city */
    private String city(Town town) {
        Place country = places.insert(PlaceFixture.country()
                .unsaved()
                .withName(town.country())
                .withCode(town.code())
                .build());
        Place city = places.insert(PlaceFixture.city()
                .unsaved()
                .withName(town.city())
                .withParentId(country.id())
                .build());
        return Objects.requireNonNull(city.id());
    }

    /** The error of a provider may carry its answer, so only the kind of the failure leaves this method. */
    private Optional<String> run(Access access) {
        Run run = RunFixture.builtIn().withModelsChosen(access.models()).build();
        String runId = Objects.requireNonNull(journal.insert(run).id());
        RunMeter meter = new RunMeter(runId, journal, ModelLimits.DEFAULT, access.table());
        String small = access.models().small();
        boolean forced = access.table().find(small).orElseThrow().forcedToolChoice();
        ModelTarget target = new ModelTarget(model.provider(), access.key(), small, forced, meter::stopRequested);
        StepScope scope = new StepScope(new HashSet<>(), new PassedInRun(), journal.recorder(runId));
        try {
            return new BuiltInFilter(meter, steps(model.evaluation()), target, scope)
                    .run()
                    .map(Enum::name);
        } catch (ProviderException e) {
            return Optional.of(e.failure().name());
        } catch (RuntimeException e) {
            return Optional.of(e.getClass().getSimpleName());
        }
    }

    private BuiltInSteps steps(EvaluationModel evaluationModel) {
        SpellingQueue spellings = new SpellingQueue(
                new PlaceStores(places, vacancies, new FakeSourceConfigRepository()),
                new FakeTownRepository().downloads(places, clock),
                clock);
        EvaluationService evaluation = new EvaluationService(
                new EvaluationStores(vacancies, criteria, runs),
                new CompanyFacts(companies, new FakeApplicationRepository(), calendar),
                spellings,
                new CityPlacesService(places),
                clock);
        CompanyStores companyStores =
                new CompanyStores(companies, vacancies, new FakeApplicationRepository(), new FakeCompanyLogoStore());
        return new BuiltInSteps(
                new WaitingWork(evaluation, spellings),
                evaluationModel,
                new EvaluationGuides(),
                new StepSaving(
                        new CompanyService(companyStores, new TakenNames(companies, settings), calendar),
                        new TranslationService(vacancies, clock)),
                new StepStores(criteria, settings, vacancies, calendar));
    }

    private FilterOutcome outcome(FilterCase vacancy, Vacancy stored) {
        Verdict verdict = switch (stored.status()) {
            case PASSED -> Verdict.PASSED;
            case FILTERED -> Verdict.REJECTED;
            default -> Verdict.MISSING;
        };
        String id = Objects.requireNonNull(stored.id());
        Optional<FilterResult> filter = stored.evaluation().findFilter();
        List<Check> checks = model.exchanges().stream()
                .filter(exchange -> exchange.tool().equals("submit_filter_check"))
                .flatMap(exchange -> checksOf(exchange, id).stream())
                .toList();
        return new FilterOutcome(
                vacancy,
                rules,
                verdict,
                claimed(id),
                breaches(filter.map(FilterResult::rules).orElse(List.of())),
                breaches(filter.map(FilterResult::unconfirmed).orElse(List.of())),
                checks);
    }

    private static List<Breach> breaches(List<RuleBreach> rules) {
        return rules.stream()
                .map(breach -> new Breach(
                        breach.criterion(),
                        Objects.requireNonNullElse(breach.quote(), ""),
                        Objects.requireNonNullElse(breach.found(), "")))
                .toList();
    }

    /** What the filter itself rejected the vacancy by; the last answer that judges it counts, as a correction does. */
    private List<Breach> claimed(String vacancyId) {
        return model.exchanges().stream()
                .filter(exchange -> exchange.tool().equals("submit_filter"))
                .map(Exchange::input)
                .filter(Objects::nonNull)
                .flatMap(input -> input.path("verdicts").valueStream())
                .filter(verdict -> verdict.path("vacancyId").asString("").equals(vacancyId))
                .reduce((_, later) -> later)
                .filter(verdict -> verdict.path("verdict").asString("").equals("reject"))
                .map(verdict -> verdict.path("rules")
                        .valueStream()
                        .map(rule -> new Breach(
                                rule.path("criterion").asString(""),
                                rule.path("quote").asString(""),
                                rule.path("found").asString("")))
                        .toList())
                .orElse(List.of());
    }

    /** The answers on the claims about one vacancy; the message of the request says which claim is about which. */
    private static List<Check> checksOf(Exchange exchange, String vacancyId) {
        JsonNode input = exchange.input();
        if (input == null) {
            return List.of();
        }
        List<Check> checks = new ArrayList<>();
        JsonNode claims =
                JSON.readTree(exchange.message().substring(exchange.message().indexOf('{')));
        for (JsonNode claim : claims.path("claims")) {
            for (JsonNode answer : input.path("claims")) {
                if (claim.path("vacancyId").asString("").equals(vacancyId)
                        && answer.path("claim")
                                .asString("")
                                .equals(claim.path("claim").asString(""))) {
                    checks.add(new Check(
                            claim.path("rule").path("label").asString(""),
                            claim.path("quote").asString(""),
                            answer.path("states").asString(""),
                            answer.path("failCase").asString(""),
                            answer.path("breaks").asString("")));
                }
            }
        }
        return checks;
    }
}
