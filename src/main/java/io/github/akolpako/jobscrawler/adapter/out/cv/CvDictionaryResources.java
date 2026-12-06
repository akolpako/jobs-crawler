package io.github.akolpako.jobscrawler.adapter.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvDictionaries;
import io.github.akolpako.jobscrawler.domain.cv.CvSection;
import io.github.akolpako.jobscrawler.domain.cv.SectionDictionary;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads {@code classpath:cv/sections.json} once, at start: a broken dictionary is a fault of the build, so the server
 * does not start with it.
 */
@Component
class CvDictionaryResources implements CvDictionaries {

    static final String SECTIONS = "cv/sections.json";

    private final SectionDictionary sections;

    CvDictionaryResources(JsonMapper json) {
        this.sections = readSections(json);
    }

    @Override
    public SectionDictionary sections() {
        return sections;
    }

    private static SectionDictionary readSections(JsonMapper json) {
        try (InputStream in = new ClassPathResource(SECTIONS).getInputStream()) {
            Map<String, List<String>> file = json.readValue(in, new TypeReference<Map<String, List<String>>>() {});
            Map<CvSection, List<String>> headings = new EnumMap<>(CvSection.class);
            file.forEach((key, values) -> headings.put(CvSection.valueOf(key.toUpperCase(Locale.ROOT)), values));
            return new SectionDictionary(headings);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + SECTIONS, e);
        }
    }
}
