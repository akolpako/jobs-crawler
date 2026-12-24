package io.github.akolpako.jobscrawler.adapter.out.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/** The texts of a card call: the criteria for the system prompt and the cards, without their texts, for the message. */
final class CardPrompt {

    private CardPrompt() {}

    static String criteria(CardCall call, JsonMapper json) {
        return FilterPrompt.criteria(call.criteria(), call.language(), json);
    }

    static String cards(CardCall call, JsonMapper json) {
        return "The cards to judge. Give a verdict for every card, then call " + ModelEvaluation.SUBMIT_CARD_CHECK
                + ".\n"
                + json.writeValueAsString(new CardsJson(call.cards().stream()
                        .map(card -> CardJson.from(card, call.placesOf(card)))
                        .toList()));
    }

    private record CardsJson(List<CardJson> cards) {}

    private record CardJson(
            String id,
            String role,
            @Nullable String company,
            @Nullable String city,
            @JsonUnwrapped PromptPlaces location,
            @Nullable LocalDate postedAt,
            FilterPrompt.AttrsJson attrs) {

        static CardJson from(Vacancy card, CityPlaces cityPlaces) {
            return new CardJson(
                    Objects.requireNonNull(card.id(), "stored vacancy has no id"),
                    card.role(),
                    card.company(),
                    cityPlaces.judgedCity(card.city()),
                    PromptPlaces.from(cityPlaces),
                    card.postedAt(),
                    FilterPrompt.AttrsJson.from(card.attrs()));
        }
    }
}
