package io.github.akolpako.jobscrawler.application.onboarding;

import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.CriteriaDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.HardRuleDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.InvalidPartException;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardUseCase;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarded;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarding;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardingStatus;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.RuleDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.SourceChoice;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.onboarding.CountryPresets;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import io.github.akolpako.jobscrawler.domain.onboarding.PresetMerge;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Localized;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Every part is checked before the first write, then each is written so that a repeat finds what is stored: the
 * country is found again, the sources are written over and criteria equal to the active ones are not written again.
 * The settings go last, as their presence is what makes the database configured.
 */
public class OnboardingService implements OnboardUseCase {

    /** The reevaluation of the settings written, which the criteria get before those settings exist. */
    static final int REEVALUATE_DAYS = Settings.DEFAULT_REEVALUATE_DAYS;

    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

    private final OnboardingStores stores;
    private final ConfigureUseCase configure;
    private final ManageCriteriaUseCase criteria;
    private final ManagePlacesUseCase places;
    private final CountryPresets presets;

    public OnboardingService(
            OnboardingStores stores,
            ConfigureUseCase configure,
            ManageCriteriaUseCase criteria,
            ManagePlacesUseCase places,
            CountryPresets presets) {
        this.stores = stores;
        this.configure = configure;
        this.criteria = criteria;
        this.places = places;
        this.presets = presets;
    }

    @Override
    public List<CountryPreset> countries() {
        return presets.all();
    }

    @Override
    public OnboardingStatus status() {
        long vacancies = Arrays.stream(VacancyStatus.values())
                .mapToLong(status -> stores.vacancies().countByStatus(status))
                .sum();
        return new OnboardingStatus(stores.settings().find().isEmpty(), vacancies);
    }

    @Override
    public Onboarded onboard(Onboarding onboarding) {
        requireNotConfigured();
        List<String> countries = part("countries", () -> countries(onboarding.countries()));
        Settings settings = settings(onboarding, merge(countries));
        Criteria changed = part("criteria", () -> criteria(onboarding.criteria()));
        List<SourceOverview> chosen = part("sources", () -> sources(onboarding.sources(), countries));
        part("keywords", () -> checkKeywords(chosen, onboarding.keywords()));

        List<SourceLocation> locations =
                countries.stream().map(this::countryLocation).toList();
        onboarding
                .sources()
                .forEach(choice -> OptimisticRetry.run(
                        () -> writeSource(choice, onboarding.keywords(), coverage(chosen, choice.id(), locations))));
        int version = writeCriteria(changed);
        requireNotConfigured();
        return new Onboarded(stores.settings().save(settings), version);
    }

    private void requireNotConfigured() {
        if (stores.settings().find().isPresent()) {
            throw new IllegalTransitionException(OnboardingRefusal.ALREADY_CONFIGURED.with());
        }
    }

    /** The presets of the chosen countries; a country without one adds nothing. */
    private Optional<PresetMerge> merge(List<String> countries) {
        return CountryPreset.merge(presets.all().stream()
                .filter(preset -> countries.contains(preset.code()))
                .toList());
    }

    private static Settings settings(Onboarding onboarding, Optional<PresetMerge> merge) {
        MainLanguage language = part("language", () -> MainLanguage.of(onboarding.language()));
        TitleRules titleRules =
                part("titleRules", () -> new TitleRules(onboarding.titlePass(), onboarding.titleFail(), List.of()));
        ZoneId fallback = merge.map(PresetMerge::zone).orElse(UTC);
        Schedule schedule =
                new Schedule(onboarding.schedule(), Schedule.DEFAULT.cron(), zone(onboarding.zone(), fallback));
        return new Settings(
                titleRules,
                merge.map(PresetMerge::companySuffixes).orElse(Settings.DEFAULT_COMPANY_SUFFIXES),
                REEVALUATE_DAYS,
                Settings.DEFAULT_DEDUP_THRESHOLD,
                merge.map(PresetMerge::duplicateWords).orElseGet(DuplicateWords::defaults),
                schedule,
                language,
                null);
    }

    private static String zone(String given, ZoneId fallback) {
        try {
            return ZoneId.of(given).getId();
        } catch (DateTimeException e) {
            return fallback.getId();
        }
    }

    /** Upper case, each once, in the order given; at least one. */
    private static List<String> countries(List<String> given) {
        if (given.isEmpty()) {
            throw new InvalidValueException(OnboardingRefusal.NO_COUNTRY.with());
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String code : given) {
            String upper = code.strip().toUpperCase(Locale.ROOT);
            if (!ISO_COUNTRIES.contains(upper)) {
                throw new InvalidValueException(PlaceRefusal.UNKNOWN_COUNTRY.with(code));
            }
            codes.add(upper);
        }
        return List.copyOf(codes);
    }

    private static Criteria criteria(CriteriaDraft draft) {
        Set<String> taken = draft.hardRules().stream()
                .map(HardRuleDraft::key)
                .filter(Objects::nonNull)
                .filter(key -> !key.isBlank())
                .collect(Collectors.toCollection(HashSet::new));
        List<Criteria.HardRule> hardRules = new ArrayList<>();
        for (HardRuleDraft rule : draft.hardRules()) {
            String key = rule.key();
            if (key == null || key.isBlank()) {
                key = Criteria.HardRule.keyFor(rule.label(), taken);
                taken.add(key);
            }
            hardRules.add(new Criteria.HardRule(
                    key, rule.label(), rule.fail(), rule.unclear(), rule.pass(), rule.countries()));
        }
        return new Criteria(hardRules, rules(draft.plus()), rules(draft.minus()), draft.notes());
    }

    private static List<Criteria.Rule> rules(List<RuleDraft> drafts) {
        return drafts.stream()
                .map(rule -> new Criteria.Rule(rule.n(), rule.text(), rule.weight(), rule.label()))
                .toList();
    }

    /**
     * The stored sources the choices name, in their order; each must have an adapter, and one that is switched on
     * must cover a chosen country or the whole world.
     */
    private List<SourceOverview> sources(List<SourceChoice> choices, List<String> countries) {
        Map<String, SourceOverview> stored = configure.sources().stream()
                .collect(Collectors.toMap(overview -> overview.config().id(), Function.identity()));
        List<SourceOverview> chosen = new ArrayList<>();
        for (SourceChoice choice : choices) {
            SourceOverview overview = stored.get(choice.id());
            if (overview == null) {
                throw refusedSource(new UnknownSourceException(choice.id()));
            }
            if (overview.badge() == null) {
                throw refusedSource(new SourceWithoutAdapterException(choice.id()));
            }
            if (choice.enabled() && outside(overview, countries)) {
                throw invalidPart(
                        "sources",
                        new InvalidValueException(OnboardingRefusal.SOURCE_OUTSIDE_COUNTRIES.with(
                                choice.id(),
                                String.join(
                                        ", ",
                                        overview.countries().stream().sorted().toList()))));
            }
            chosen.add(overview);
        }
        return chosen;
    }

    private static boolean outside(SourceOverview overview, List<String> countries) {
        return !overview.countries().isEmpty() && countries.stream().noneMatch(overview.countries()::contains);
    }

    private static InvalidPartException refusedSource(LocalizedException refusal) {
        return invalidPart("sources", refusal);
    }

    private static Void checkKeywords(List<SourceOverview> chosen, List<String> keywords) {
        chosen.forEach(overview -> {
            SourceConfig config = overview.config();
            new SourceConfig(
                    config.id(), true, keywords, List.of(), config.limits(), config.cardCheck(), config.version());
        });
        return null;
    }

    private SourceLocation countryLocation(String code) {
        Place country = places.create(List.of(PlaceStep.country(code)), Actor.USER);
        String id = Objects.requireNonNull(country.id(), "a stored place has an id");
        return new SourceLocation(Locale.of("", code).getDisplayCountry(Locale.ENGLISH), id);
    }

    /** A site of its own countries searches only there; a site of the whole world gets a location per country. */
    private static List<SourceLocation> coverage(
            List<SourceOverview> chosen, String id, List<SourceLocation> locations) {
        boolean worldwide = chosen.stream()
                .filter(overview -> overview.config().id().equals(id))
                .anyMatch(overview -> overview.countries().isEmpty());
        return worldwide ? locations : List.of();
    }

    private void writeSource(SourceChoice choice, List<String> keywords, List<SourceLocation> locations) {
        SourceConfig stored =
                stores.sources().findById(choice.id()).orElseThrow(() -> new UnknownSourceException(choice.id()));
        stores.sources()
                .save(new SourceConfig(
                        stored.id(),
                        choice.enabled(),
                        keywords,
                        locations,
                        stored.limits(),
                        stored.cardCheck(),
                        stored.version()));
    }

    /** Criteria equal to the active ones were written by a call broken off later. */
    private int writeCriteria(Criteria changed) {
        Optional<CriteriaVersion> active = criteria.active();
        if (active.isPresent() && active.get().criteria().equals(changed)) {
            return active.get().version();
        }
        return criteria.save(changed, REEVALUATE_DAYS).version().version();
    }

    private static <T> T part(String part, Supplier<T> check) {
        try {
            return check.get();
        } catch (InvalidValueException e) {
            throw invalidPart(part, e);
        }
    }

    private static <E extends RuntimeException & Localized> InvalidPartException invalidPart(String part, E refusal) {
        return new InvalidPartException(part, OnboardingRefusal.INVALID_PART.with(part, refusal.message()), refusal);
    }
}
