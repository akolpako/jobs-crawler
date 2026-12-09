package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Saves exactly what the user sent over the version the user read, without retries: a stale save is refused. */
public class ConfigurationService implements ConfigureUseCase, MainLanguageQuery {

    private final SettingsRepository settings;
    private final SourceConfigRepository sources;
    private final SourceAdapters adapters;
    private final SourceUsage usage;
    private final PlaceRepository places;

    public ConfigurationService(
            SettingsRepository settings,
            SourceConfigRepository sources,
            SourceAdapters adapters,
            SourceUsage usage,
            PlaceRepository places) {
        this.settings = settings;
        this.sources = sources;
        this.adapters = adapters;
        this.usage = usage;
        this.places = places;
    }

    @Override
    public Optional<Settings> settings() {
        return settings.find();
    }

    @Override
    public MainLanguage mainLanguage() {
        return settings.find().map(Settings::language).orElse(MainLanguage.EN);
    }

    @Override
    public Settings saveSettings(Settings settings) {
        if (settings.version() == null) {
            throw new ConcurrentUpdateException(StoreRefusal.SETTINGS_UNVERSIONED.with());
        }
        return this.settings.save(settings);
    }

    @Override
    public List<SourceOverview> sources() {
        return sources.findAll().stream()
                .map(config -> usage.overview(config, adapters))
                .toList();
    }

    @Override
    public SourceLocation locationAt(String placeId) {
        Place place = places.findById(placeId).orElseThrow(() -> noPlace(placeId));
        return new SourceLocation(place.name(), Objects.requireNonNull(place.id(), "a stored place has an id"));
    }

    @Override
    public SourceConfig saveSource(SourceConfig config) {
        SourceConfig stored = sources.findById(config.id()).orElseThrow(() -> new UnknownSourceException(config.id()));
        if (!adapters.has(config.id())) {
            throw new SourceWithoutAdapterException(config.id());
        }
        if (config.version() == null) {
            throw new ConcurrentUpdateException(StoreRefusal.SOURCE_UNVERSIONED.with());
        }
        requireNewPlaces(config, stored);
        requireSearchableLocations(config, stored);
        return sources.save(config);
    }

    /** A place linked before stays readable even when it is gone, as one an imported archive names. */
    private void requireNewPlaces(SourceConfig config, SourceConfig stored) {
        Optional<String> unknown = config.locations().stream()
                .map(SourceLocation::placeId)
                .filter(Objects::nonNull)
                .filter(placeId -> !stored.links(placeId))
                .filter(placeId -> places.findById(placeId).isEmpty())
                .findFirst();
        if (unknown.isPresent()) {
            throw noPlace(unknown.get());
        }
    }

    /** A location saved before stays, as one an imported archive or an older adapter left. */
    private void requireSearchableLocations(SourceConfig config, SourceConfig stored) {
        Set<String> before =
                stored.locations().stream().map(SourceLocation::query).collect(Collectors.toSet());
        config.locations().stream()
                .map(SourceLocation::query)
                .filter(query -> !before.contains(query))
                .flatMap(query -> adapters.locationRefusal(config.id(), query).stream())
                .findFirst()
                .ifPresent(refusal -> {
                    throw new InvalidValueException(refusal);
                });
    }

    private static InvalidValueException noPlace(String placeId) {
        return new InvalidValueException(ConfigurationRefusal.UNKNOWN_PLACE.with(placeId));
    }

    @Override
    public List<String> addMissingSources() {
        Set<String> stored = sources.findAll().stream().map(SourceConfig::id).collect(Collectors.toSet());
        List<String> added = new ArrayList<>();
        adapters.all().stream()
                .filter(adapter -> !stored.contains(adapter.id()))
                .forEach(adapter -> {
                    SourceConfig config = adapter.defaultConfig();
                    if (!config.id().equals(adapter.id()) || config.enabled() || config.version() != null) {
                        throw new IllegalStateException("The default config of source '" + adapter.id()
                                + "' must carry its id, be switched off and have no version");
                    }
                    try {
                        sources.save(config);
                        added.add(config.id());
                    } catch (ConcurrentUpdateException e) {
                        // Another instance stored it first.
                    }
                });
        return List.copyOf(added);
    }
}
