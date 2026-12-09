package io.github.akolpako.jobscrawler.domain.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.fixture.CountryPresetFixture;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CountryPresetTest {

    @Nested
    class Checks {

        static Stream<Arguments> broken() {
            return Stream.of(
                    Arguments.of("code not ISO", CountryPresetFixture.ch().withCode("XX")),
                    Arguments.of("unknown zone", CountryPresetFixture.ch().withZone("Mars/Olympus")),
                    Arguments.of("unknown currency", CountryPresetFixture.ch().withCurrency("XYZ1")),
                    Arguments.of("unknown language", CountryPresetFixture.ch().withLanguages("de", "xx")),
                    Arguments.of(
                            "first fail not a level word",
                            CountryPresetFixture.ch().withFirstFail("lehrling")),
                    Arguments.of("repeated word", CountryPresetFixture.ch().withPassWords("entwickler", "Entwickler")),
                    Arguments.of("blank word", CountryPresetFixture.ch().withPassWords("entwickler", " ")),
                    Arguments.of("title rule refused", CountryPresetFixture.ch().withPassWords("*")),
                    Arguments.of("no company suffix", CountryPresetFixture.ch().withCompanySuffixes()),
                    Arguments.of("dedup word of two", CountryPresetFixture.es().withDedupLevelWords("en prácticas")));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("broken")
        void create_broken_isRefused(String name, CountryPresetFixture preset) {
            assertThatThrownBy(preset::build).isInstanceOf(RuntimeException.class);
        }

        @Test
        void create_presetsOfTheBuild_areValid() {
            List<CountryPreset> presets = List.of(
                    CountryPresetFixture.ch().build(), CountryPresetFixture.es().build());

            assertThat(presets).extracting(CountryPreset::code).containsExactly("CH", "ES");
        }
    }

    @Nested
    class Merge {

        @Test
        void merge_none_isEmpty() {
            Optional<PresetMerge> merge = CountryPreset.merge(List.of());

            assertThat(merge).isEmpty();
        }

        @Test
        void merge_switzerland_isWhatTheOnboardingWroteBefore() {
            Optional<PresetMerge> merge =
                    CountryPreset.merge(List.of(CountryPresetFixture.ch().build()));

            assertThat(merge)
                    .contains(new PresetMerge(
                            ZoneId.of("Europe/Zurich"),
                            List.of("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)"),
                            DuplicateWords.defaults()));
        }

        @Test
        void merge_spain_hasItsSuffixesOnly() {
            Optional<PresetMerge> merge =
                    CountryPreset.merge(List.of(CountryPresetFixture.es().build()));

            assertThat(merge)
                    .get()
                    .extracting(PresetMerge::zone, PresetMerge::companySuffixes)
                    .containsExactly(
                            ZoneId.of("Europe/Madrid"),
                            List.of("S.L.", "S.L.U.", "S.A.", "SL", "SLU", "SA", "Ltd", "Inc"));
        }

        @Test
        void merge_twoCountriesGivenOutOfOrder_unitesByCodeKeepingTheFirstSpelling() {
            Optional<PresetMerge> merge = CountryPreset.merge(List.of(
                    CountryPresetFixture.es().build(), CountryPresetFixture.ch().build()));

            assertThat(merge)
                    .get()
                    .extracting(PresetMerge::zone, PresetMerge::companySuffixes)
                    .containsExactly(
                            ZoneId.of("Europe/Zurich"),
                            List.of(
                                    "AG",
                                    "SA",
                                    "GmbH",
                                    "Ltd",
                                    "Inc",
                                    "(Schweiz)",
                                    "S.L.",
                                    "S.L.U.",
                                    "S.A.",
                                    "SL",
                                    "SLU"));
        }

        @Test
        void merge_dedupWords_areAddedToTheDefaultsOnce() {
            Optional<PresetMerge> merge = CountryPreset.merge(List.of(
                    CountryPresetFixture.ch().build(), CountryPresetFixture.es().build()));

            assertThat(merge).get().extracting(PresetMerge::duplicateWords).satisfies(words -> {
                assertThat(words.levelWords())
                        .startsWith(DuplicateWords.DEFAULT_LEVEL_WORDS.toArray(String[]::new))
                        .endsWith("head", "becario", "becaria", "practicas");
                assertThat(words.referenceLabels())
                        .endsWith("Riferimento", "Referencia", "Código de oferta")
                        .containsOnlyOnce("Ref.");
            });
        }
    }
}
