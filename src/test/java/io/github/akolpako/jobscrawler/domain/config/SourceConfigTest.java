package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceConfigTest {

    private static final SourceLimits LIMITS = new SourceLimits(30, 100, 1000, 60, 400);

    private static SourceConfig config(List<String> keywords, List<String> locations) {
        return linked(keywords, locations.stream().map(SourceLocation::of).toList());
    }

    private static SourceConfig linked(List<String> keywords, List<SourceLocation> locations) {
        return SourceConfig.unsaved("jobsch", true, keywords, locations, LIMITS);
    }

    @Test
    void searches_keywordsAndLocations_eachKeywordInEachLocation() {
        SourceConfig config = config(List.of("java", "kotlin"), List.of("Bern", "Zurich"));

        assertThat(config.searches())
                .containsExactly(
                        new SearchQuery("java", "Bern"), new SearchQuery("java", "Zurich"),
                        new SearchQuery("kotlin", "Bern"), new SearchQuery("kotlin", "Zurich"));
    }

    @Test
    void searches_noLocations_eachKeywordWithoutOne() {
        SourceConfig config = config(List.of("java", "kotlin"), List.of());

        assertThat(config.searches()).containsExactly(new SearchQuery("java", null), new SearchQuery("kotlin", null));
    }

    @Test
    void searches_noKeywords_none() {
        assertThat(config(List.of(), List.of("Bern")).searches()).isEmpty();
    }

    @Test
    void create_wordsWithSpaces_areTrimmed() {
        SourceConfig config = config(List.of(" spring boot "), List.of(" Bern"));

        assertThat(config)
                .extracting(SourceConfig::keywords, SourceConfig::locations)
                .containsExactly(List.of("spring boot"), List.of(SourceLocation.of("Bern")));
    }

    @Test
    void searches_linkedLocation_searchesItsQuery() {
        SourceConfig config = linked(List.of("java"), List.of(new SourceLocation("Switzerland", "place-ch")));

        assertThat(config.searches()).containsExactly(new SearchQuery("java", "Switzerland"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void create_blankQuery_isRejected(String query) {
        assertThatThrownBy(() -> linked(List.of("java"), List.of(new SourceLocation(query, "place-ch"))))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("locations[].query must not be blank");
    }

    @Test
    void create_twoLocationsOfOnePlace_areKept() {
        SourceConfig config = linked(
                List.of("java"),
                List.of(new SourceLocation("Genf", "place-ge"), new SourceLocation("Genève", "place-ge")));

        assertThat(config.searches())
                .containsExactly(new SearchQuery("java", "Genf"), new SearchQuery("java", "Genève"));
    }

    @Test
    void relinked_movesOnlyTheLocationsOfThePlace() {
        SourceConfig config = linked(
                List.of("java"),
                List.of(new SourceLocation("Genf", "place-genf"), new SourceLocation("Bern", "place-bern")));

        assertThat(config.relinked("place-genf", "place-ge").locations())
                .containsExactly(new SourceLocation("Genf", "place-ge"), new SourceLocation("Bern", "place-bern"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void create_blankKeyword_isRejected(String keyword) {
        assertThatThrownBy(() -> config(List.of("java", keyword), List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("keywords[] must not be blank");
    }

    @Test
    void create_sameKeywordTwiceIgnoringCase_isRejected() {
        assertThatThrownBy(() -> config(List.of("java", "Java "), List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("keywords has 'Java' twice");
    }

    @Test
    void create_sameLocationTwice_isRejected() {
        assertThatThrownBy(() -> config(List.of("java"), List.of("Bern", "bern")))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("locations has 'bern' twice");
    }
}
