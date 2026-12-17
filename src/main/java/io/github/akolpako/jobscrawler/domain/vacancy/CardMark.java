package io.github.akolpako.jobscrawler.domain.vacancy;

import java.time.Instant;
import java.util.Objects;

/** What is known about the card of a vacancy waiting for its text. */
public sealed interface CardMark {

    /**
     * The card was judged and not rejected.
     *
     * @param criteriaVersion the criteria version it was judged with
     */
    record Judged(CardAdvice advice, int criteriaVersion, Instant at) implements CardMark {

        public Judged {
            Objects.requireNonNull(advice, "advice");
            Objects.requireNonNull(at, "at");
        }
    }

    /**
     * The user returned the vacancy: its text is downloaded and its card is never judged again, whatever the criteria
     * become.
     */
    record UserReturned(Instant at) implements CardMark {

        public UserReturned {
            Objects.requireNonNull(at, "at");
        }
    }
}
