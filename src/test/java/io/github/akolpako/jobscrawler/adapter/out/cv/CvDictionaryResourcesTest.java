package io.github.akolpako.jobscrawler.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvSection;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class CvDictionaryResourcesTest {

    private final CvChecks checks = new CvChecks(new CvDictionaryResources(new JsonMapper()).sections());

    private static List<CvSection> others(CvSection section) {
        return Arrays.stream(CvSection.values())
                .filter(other -> other != section)
                .toList();
    }

    @ParameterizedTest
    @CsvSource({
        "Work Experience, EXPERIENCE",
        "Beruflicher Werdegang, EXPERIENCE",
        "Expérience professionnelle, EXPERIENCE",
        "Aus- und Weiterbildung, EDUCATION",
        "Formation, EDUCATION",
        "IT-Kenntnisse, SKILLS",
        "Compétences, SKILLS",
        "Über mich, SUMMARY",
        "Sprachkenntnisse, LANGUAGES",
        "Zertifikate, CERTIFICATIONS"
    })
    void sections_headingOfShippedDictionary_isFound(String heading, CvSection section) {
        CvFixture cv = CvFixture.create()
                .withExtract(CvExtractFixture.create()
                        .withText("Alex Example\n" + heading + "\n")
                        .build());

        assertThat(checks.general(cv.build()))
                .filteredOn(CvFinding.Sections.class::isInstance)
                .singleElement()
                .isEqualTo(new CvFinding.Sections(List.of(section), others(section)));
    }
}
