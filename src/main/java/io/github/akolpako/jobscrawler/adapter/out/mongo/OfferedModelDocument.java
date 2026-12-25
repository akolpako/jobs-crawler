package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A model the provider offered a key, inside {@link ModelKeyDocument}.
 *
 * @param line      {@code null} when the provider gave none
 * @param createdAt {@code null} when the provider gave none
 * @param webSearch {@code null} when the provider did not say
 * @param efforts   absent in documents stored before the server read them
 */
record OfferedModelDocument(
        String id,
        String name,
        @Nullable String line,
        String lifecycle,
        @Nullable Instant createdAt,
        @Nullable Boolean webSearch,
        @Nullable List<String> efforts) {

    static OfferedModelDocument from(OfferedModel model) {
        return new OfferedModelDocument(
                model.id(),
                model.name(),
                model.line(),
                Keys.of(model.lifecycle()),
                model.createdAt(),
                model.webSearch(),
                model.efforts().stream().map(Keys::of).toList());
    }

    OfferedModel toDomain() {
        List<String> levels = efforts;
        return new OfferedModel(
                id,
                name,
                line,
                Keys.parse(ModelLifecycle.class, lifecycle),
                createdAt,
                webSearch,
                levels == null
                        ? List.of()
                        : levels.stream()
                                .map(level -> Keys.parse(Effort.class, level))
                                .toList());
    }
}
