package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A model the provider offered a key, inside {@link ModelKeyDocument}.
 *
 * @param line      {@code null} when the provider gave none
 * @param createdAt {@code null} when the provider gave none
 * @param webSearch {@code null} when the provider did not say
 */
record OfferedModelDocument(
        String id,
        String name,
        @Nullable String line,
        String lifecycle,
        @Nullable Instant createdAt,
        @Nullable Boolean webSearch) {

    static OfferedModelDocument from(OfferedModel model) {
        return new OfferedModelDocument(
                model.id(),
                model.name(),
                model.line(),
                Keys.of(model.lifecycle()),
                model.createdAt(),
                model.webSearch());
    }

    OfferedModel toDomain() {
        return new OfferedModel(id, name, line, Keys.parse(ModelLifecycle.class, lifecycle), createdAt, webSearch);
    }
}
