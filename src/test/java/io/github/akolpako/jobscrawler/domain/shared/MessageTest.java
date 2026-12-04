package io.github.akolpako.jobscrawler.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MessageTest {

    private static final Message TOO_SHORT = VacancyRefusal.TRANSLATION_TOO_SHORT.with(1200, 30000);

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            EN | The translation has 1200 characters for a text of 30000: translate the whole text, keeping its paragraphs and lists, do not summarise it
            RU | В переводе символов: 1200, в тексте: 30000. Переведите текст целиком, сохраняя абзацы и списки, без пересказа
            DE | Die Übersetzung hat 1200 Zeichen für einen Text von 30000: übersetzen Sie den ganzen Text mit seinen Absätzen und Listen, fassen Sie ihn nicht zusammen
            """)
    void in_numbers_writesThemAsPlainDigits(MainLanguage language, String expected) {
        assertThat(TOO_SHORT.in(language)).isEqualTo(expected);
    }

    @Test
    void in_jvmInAnotherLanguage_writesEnglishFromTheBaseFile() {
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.GERMAN);
        String english = SharedRefusal.BLANK.with("text").in(MainLanguage.EN);
        Locale.setDefault(before);

        assertThat(english).isEqualTo("text must not be blank");
    }

    @Test
    void in_inputWithBracesAndApostrophes_keepsItAsGiven() {
        Message message = SharedRefusal.UNKNOWN_LANGUAGE.with("{0} it's '{1}'", "en, ru, de");

        assertThat(message.in(MainLanguage.RU)).isEqualTo("Неизвестный язык «{0} it's '{1}'», допустимы: en, ru, de");
    }

    @Test
    void in_nestedMessage_writesItInTheSameLanguage() {
        Message message = new Message(VacancyRefusal.NOT_LINKED, List.of(SharedRefusal.BLANK.with("text")));

        assertThat(message.in(MainLanguage.DE))
                .isEqualTo("Stelle text darf nicht leer sein ist mit keinem Duplikat verknüpft");
    }

    @Test
    void in_verbatim_isTheSameInEveryLanguage() {
        Message message = Message.verbatim("Vacancy v1 is FETCHED: {0}");

        assertThat(List.of(message.in(MainLanguage.EN), message.in(MainLanguage.RU)))
                .containsOnly("Vacancy v1 is FETCHED: {0}");
    }

    @Test
    void new_dateValue_isRefused() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SharedRefusal.BLANK.with(LocalDate.of(2026, 11, 15)))
                .withMessageContaining("LocalDate");
    }

    @Test
    void refusal_inAnyMainLanguage_givesEnglishForTheLog() {
        InvalidValueException refusal = new InvalidValueException(SharedRefusal.BLANK.with("text"));

        assertThat(refusal)
                .hasMessage("text must not be blank")
                .extracting(InvalidValueException::message)
                .isEqualTo(SharedRefusal.BLANK.with("text"));
    }
}
