package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.company.CompanyService;
import io.github.akolpako.jobscrawler.application.company.CompanyStores;
import io.github.akolpako.jobscrawler.application.company.TakenNames;
import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town;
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
import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.model.TaskModels;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.TranslationService;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * What a step of the built-in evaluation works on when it is measured: one batch of made-up vacancies under one variant
 * of the rules, on stores of its own in memory. Only the model is outside.
 */
final class MeasurementStores {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final LocalDate POSTED = LocalDate.parse("2026-12-01");

    private final MutableClock clock = new MutableClock(NOW);
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final PipelineClock calendar = new PipelineClock(settings, clock);
    private final FakeModelCallJournal calls = new FakeModelCallJournal();
    private final BuiltInJournal journal = new BuiltInJournal(runs, new FakeRefusalResets(), clock, calls);
    private final Map<Town, String> cities = new EnumMap<>(Town.class);

    MeasurementStores(FilterRules rules) {
        settings.replace(SettingsFixture.create().withLanguage(rules.language()).build());
        criteria.insert(CriteriaFixture.create()
                .withHardRules(rules.hardRules())
                .withNotes(rules.notes())
                .firstVersion(NOW));
    }

    /** The key and the tier whose models a run of the built-in evaluation takes for its tasks. */
    record Access(ApiKey key, ModelTier tier, TaskModels models) {

        ModelRef model(AiTask task) {
            TaskModel found =
                    models.resolve(task, ProviderKind.ANTHROPIC, new ModelChoice.Auto(tier), ModelLists.NOT_ASKED);
            return ((TaskModel.Ready) found).model();
        }
    }

    /** The step that is measured. */
    interface Step {

        Optional<StopReason> run(RunMeter meter, BuiltInSteps steps, ModelTarget target, StepScope scope);
    }

    /** @return the id of the stored vacancy */
    String store(FilterCase vacancy, UnaryOperator<VacancyFixture> status) {
        Vacancy stored = StoredVacancies.store(
                vacancies,
                status.apply(VacancyFixture.create()
                        .withRole(vacancy.role())
                        .withCompany(null, vacancy.company())
                        .withCity(vacancy.town().city())
                        .withPlaceIds(cities.computeIfAbsent(vacancy.town(), this::city))
                        .withPostedAt(POSTED)
                        .withAttrs(Attrs.NONE)
                        .withText(vacancy.text())));
        return Objects.requireNonNull(stored.id());
    }

    Vacancy vacancy(String id) {
        return vacancies.get(id);
    }

    /** The calls of the step so far, with what the server took of each. */
    List<ModelCall> calls() {
        return calls.calls();
    }

    /**
     * Runs a step with one model. The error of a provider may carry its answer, so only the kind of the failure leaves
     * this method.
     *
     * @return why the step ended early; empty when it went through the batch
     */
    Optional<String> run(MeasuredModel model, Access access, AiTask task, Step step) {
        Run run = RunFixture.builtIn().withModelsChosen().build();
        String runId = Objects.requireNonNull(journal.insert(run).id());
        RunMeter meter = new RunMeter(
                runId, journal, ModelLimits.DEFAULT, access.models().tables());
        ModelTarget target = access.models().target(access.model(task), access.key(), meter::stopRequested);
        StepScope scope = new StepScope(new HashSet<>(), new PassedInRun(), journal.recorder(runId));
        try {
            return step.run(meter, steps(model.evaluation()), target, scope).map(Enum::name);
        } catch (ProviderException e) {
            return Optional.of(e.failure().name());
        } catch (RuntimeException e) {
            return Optional.of(e.getClass().getSimpleName());
        }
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

    private BuiltInSteps steps(EvaluationModel evaluationModel) {
        SpellingQueue spellings = new SpellingQueue(
                new PlaceStores(places, vacancies, new FakeSourceConfigRepository()),
                new FakeTownRepository().downloads(places, clock),
                new SourceCountries(Map.of()),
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
}
