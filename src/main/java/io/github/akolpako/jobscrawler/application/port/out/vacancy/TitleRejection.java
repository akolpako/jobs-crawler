package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy rejected by its title, read without the rest of it.
 *
 * @param failWord the fail word that rejected the title; {@code null} when the rejection was stored without one
 */
public record TitleRejection(
        String id, String role, @Nullable String failWord) {

    public TitleRejection {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(role, "role");
    }
}
