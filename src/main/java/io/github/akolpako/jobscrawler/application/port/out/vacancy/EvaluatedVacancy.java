package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy evaluated with criteria, read without its text.
 *
 * @param criteriaVersion the criteria version of its evaluation
 * @param postedAt        the earliest publication date of its sources; {@code null} when no source gives one
 * @param discoveredAt    when it was first stored
 */
public record EvaluatedVacancy(
        String id, int criteriaVersion, @Nullable LocalDate postedAt, Instant discoveredAt) {

    public EvaluatedVacancy {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(discoveredAt, "discoveredAt");
    }

    /** The day it was published, or stored when no source gives one. */
    public LocalDate postedOn(ZoneId zone) {
        return postedOn(postedAt, discoveredAt, zone);
    }

    /** The day a vacancy was published, or stored when no source gives one. */
    public static LocalDate postedOn(@Nullable LocalDate postedAt, Instant discoveredAt, ZoneId zone) {
        return postedAt != null ? postedAt : LocalDate.ofInstant(discoveredAt, zone);
    }
}
