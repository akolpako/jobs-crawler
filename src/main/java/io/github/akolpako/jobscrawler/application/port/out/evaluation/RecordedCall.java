package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A call as the journal holds it. Its answer is not read with it: {@link ModelCallJournal#findAnswer} gives it.
 *
 * @param call        with no answer
 * @param answerUntil until when the answer is kept; {@code null} when none was kept
 */
public record RecordedCall(
        String id, ModelCall call, @Nullable Instant answerUntil) {

    public RecordedCall {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(call, "call");
    }
}
