package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import java.util.Objects;

/**
 * The model's verdict on one card, before the server checks it ({@code CardCheck}).
 *
 * @param role the role of the card as the model gave it back
 */
public record CardSubmission(String vacancyId, String role, CardVerdict verdict) {

    public CardSubmission {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(verdict, "verdict");
    }
}
