package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A model of the table of a provider: the server knows its price.
 *
 * @param longPrompt        {@code null} when the price does not depend on the length of the prompt
 * @param forcedToolChoice  whether the model answers when it is made to call the tool of the answer; a model that
 *     thinks before it answers does not, and is asked to call it instead
 * @param ratingForcedToolChoice the same for the rating of vacancies: a model that can be made to call the tool answers
 *     without thinking then, so one that misses broken rules this way is asked instead
 */
public record KnownModel(
        String id,
        String name,
        String line,
        TokenPrice price,
        @Nullable LongPrompt longPrompt,
        boolean forcedToolChoice,
        boolean ratingForcedToolChoice) {

    public KnownModel {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(line, "line");
        Objects.requireNonNull(price, "price");
    }

    /** The prices of a call with {@code promptTokens} of input, the cache included. */
    public TokenPrice priceFor(long promptTokens) {
        LongPrompt longer = longPrompt;
        return longer != null && promptTokens > longer.aboveTokens() ? longer.price() : price;
    }
}
