package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** A vacancy that shows where a spelling comes from. */
record ExampleBody(String id, String role, @Nullable String company) {

    static ExampleBody from(Vacancy vacancy) {
        return new ExampleBody(
                Objects.requireNonNull(vacancy.id(), "a stored vacancy has an id"), vacancy.role(), vacancy.company());
    }
}
