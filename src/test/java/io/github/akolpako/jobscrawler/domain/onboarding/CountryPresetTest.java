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
                    Arguments.of(
                            "code not ISO",
                            CountryPresetFixture.ch().withCode("XX"),
                            "Not an ISO 3166 country code: XX"),
                    Arguments.of("unknown zone", CountryPresetFixture.ch().withZone("Mars/Olympus"), "Mars/Olympus"),
                    Arguments.of(
                            "unknown language",
                            CountryPresetFixture.ch().withLanguages("de", "xx"),
                            "Not an ISO 639-1 language: xx"),
                    Arguments.of(
                            "first fail not a level word",
                            CountryPresetFixture.ch().withFirstFail("lehrling"),
                            "firstFail must be levelFailWords"),
                    Arguments.of(
                            "repeated word",
                            CountryPresetFixture.ch().withPassWords("entwickler", "Entwickler"),
                            "passWords repeats"),
                    Arguments.of(
                            "blank word",
                            CountryPresetFixture.ch().withPassWords("entwickler", " "),
                            "passWords must not have blank entries"),
                    Arguments.of("title rule refused", CountryPresetFixture.ch().withPassWords("*"), "*"),
                    Arguments.of(
                            "no company suffix",
                            CountryPresetFixture.ch().withCompanySuffixes(),
                            "companySuffixes must not be empty"),
                    Arguments.of(
                            "dedup word of two",
                            CountryPresetFixture.es().withDedupLevelWords("en prácticas"),
                            "dedupLevelWords must be single words"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("broken")
        void create_broken_isRefusedWithTheReason(String name, CountryPresetFixture preset, String reason) {
            assertThatThrownBy(preset::build).hasMessageContaining(reason);
        }

        @Test
        void create_unknownCurrency_isRefused() {
            CountryPresetFixture preset = CountryPresetFixture.ch().withCurrency("XYZ1");

            assertThatThrownBy(preset::build).isExactlyInstanceOf(IllegalArgumentException.class);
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
