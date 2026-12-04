package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlaceHoldsTest {

    @Test
    void refusal_everythingHolds_namesItInWords() {
        PlaceHolds holds = new PlaceHolds(true, true, true, List.of("LinkedIn"));

        assertThat(holds.refusal("Zürich").in(MainLanguage.EN))
                .isEqualTo("Zürich cannot be deleted: it has vacancies, spellings and "
                        + "places in it and is used by a location of LinkedIn.");
    }

    @Test
    void refusal_onlyLocations_saysWhoUsesIt() {
        PlaceHolds holds = new PlaceHolds(false, false, false, List.of("LinkedIn", "jobs.ch"));

        assertThat(holds.refusal("Switzerland").in(MainLanguage.EN))
                .isEqualTo("Switzerland is used by a location of LinkedIn and jobs.ch.");
    }

    @Test
    void refusal_manyLocationsInRussian_listsThemWithAnd() {
        PlaceHolds holds = new PlaceHolds(false, false, false, List.of("LinkedIn", "jobs.ch", "Indeed"));

        assertThat(holds.refusal("Switzerland").in(MainLanguage.RU))
                .isEqualTo("Switzerland использует локация LinkedIn, jobs.ch и Indeed.");
    }

    @Test
    void refusal_fourLocationsInGerman_listsThemWithCommasAndUnd() {
        PlaceHolds holds = new PlaceHolds(false, false, false, List.of("LinkedIn", "jobs.ch", "Indeed", "Example"));

        assertThat(holds.refusal("Schweiz").in(MainLanguage.DE)).contains("LinkedIn, jobs.ch, Indeed und Example");
    }

    @Test
    void refusal_everythingHoldsAndFourLocations_listsEveryKind() {
        PlaceHolds holds = new PlaceHolds(true, true, true, List.of("A", "B", "C", "D"));

        assertThat(holds.refusal("Zürich").in(MainLanguage.EN))
                .isEqualTo("Zürich cannot be deleted: it has vacancies, spellings and "
                        + "places in it and is used by a location of A, B, C and D.");
    }

    @Test
    void and_cityAndItsRegion_holdWhatEitherHolds() {
        PlaceHolds city = new PlaceHolds(true, false, false, List.of("LinkedIn"));

        PlaceHolds both = city.and(new PlaceHolds(false, false, true, List.of("LinkedIn")));

        assertThat(both).isEqualTo(new PlaceHolds(true, false, true, List.of("LinkedIn")));
    }

    @Test
    void free_nothingHolds_isFree() {
        assertThat(new PlaceHolds(false, false, false, List.of()).free()).isTrue();
    }
}
