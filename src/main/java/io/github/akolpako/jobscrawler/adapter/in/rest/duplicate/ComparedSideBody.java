package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.domain.duplicate.TextChunk;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One vacancy of two compared, with its text cut into chunks.
 *
 * @param text   the text the chunks point into; {@code null} when the vacancy has none
 * @param chunks in the order of the text; empty without a text
 */
record ComparedSideBody(
        DuplicateVacancyBody vacancy, @Nullable String text, List<ChunkBody> chunks) {

    static ComparedSideBody of(DuplicateVacancyBody vacancy, @Nullable String text, List<TextChunk> chunks) {
        return new ComparedSideBody(
                vacancy, text, chunks.stream().map(ChunkBody::from).toList());
    }
}
