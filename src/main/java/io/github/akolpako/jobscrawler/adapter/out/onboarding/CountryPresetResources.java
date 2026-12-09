package io.github.akolpako.jobscrawler.adapter.out.onboarding;

import io.github.akolpako.jobscrawler.application.port.out.onboarding.CountryPresets;
import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads {@code classpath:countries/<CC>.json} once, at start: a broken preset is a fault of the build, so the server
 * does not start with it, and the error names the file.
 */
@Component
class CountryPresetResources implements CountryPresets {

    static final String PATTERN = "classpath*:countries/*.json";

    private final List<CountryPreset> presets;

    CountryPresetResources(JsonMapper json) {
        this.presets = read(json, PATTERN);
    }

    @Override
    public List<CountryPreset> all() {
        return presets;
    }

    static List<CountryPreset> read(JsonMapper json, String pattern) {
        ObjectReader reader =
                json.readerFor(CountryPreset.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        List<CountryPreset> read = new ArrayList<>();
        for (Resource resource : resources(pattern)) {
            read.add(preset(reader, resource));
        }
        read.sort(Comparator.comparing(CountryPreset::code));
        return List.copyOf(read);
    }

    private static Resource[] resources(String pattern) {
        try {
            return new PathMatchingResourcePatternResolver().getResources(pattern);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + pattern, e);
        }
    }

    // Any failure of a file of the build stops the start; it is wrapped only to name the file.
    private static CountryPreset preset(ObjectReader reader, Resource resource) {
        String file = Objects.requireNonNullElse(resource.getFilename(), resource.getDescription());
        CountryPreset preset;
        try (InputStream in = resource.getInputStream()) {
            preset = reader.readValue(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the country preset " + file, e);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Broken country preset " + file + ": " + e.getMessage(), e);
        }
        if (!file.equals(preset.code() + ".json")) {
            throw new IllegalStateException("Country preset " + file + " has the code " + preset.code());
        }
        return preset;
    }
}
