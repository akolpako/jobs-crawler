package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;

class VacancyCardTest {

    @Test
    void new_invisibleCharacters_areRemovedFromRoleCompanyAndCity() {
        VacancyCard card = VacancyCardFixture.create()
                .withRole("Senior Ja​va Engi­neer‮")
                .withCompany("﻿Example⁠ AG")
                .withCity("Z‌urich\u0007")
                .build();

        assertThat(card.role()).isEqualTo("Senior Java Engineer");
        assertThat(card.company()).isEqualTo("Example AG");
        assertThat(card.city()).isEqualTo("Zurich");
    }

    @Test
    void new_onlyInvisibleCompanyAndCity_becomeNull() {
        VacancyCard card =
                VacancyCardFixture.create().withCompany("​").withCity(" ‍ ").build();

        assertThat(card.company()).isNull();
        assertThat(card.city()).isNull();
    }

    @Test
    void new_onlyInvisibleRole_throws() {
        VacancyCardFixture fixture = VacancyCardFixture.create().withRole("​​");

        assertThatThrownBy(fixture::build)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("role must not be blank");
    }

    @Test
    void new_visibleText_isUnchanged() {
        VacancyCard card = VacancyCardFixture.create()
                .withRole("Senior Software Engineer (80-100%)")
                .withCompany("Müller & Söhne AG")
                .withCity("Zürich")
                .build();

        assertThat(card.role()).isEqualTo("Senior Software Engineer (80-100%)");
        assertThat(card.company()).isEqualTo("Müller & Söhne AG");
        assertThat(card.city()).isEqualTo("Zürich");
    }
}
