package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/** @param date the month it happened, for example 2026-03 */
record RedFlagInput(
        @JsonPropertyDescription("What happened") String fact,

        @JsonPropertyDescription("Where it was found, usually a URL")
        String source,

        @JsonPropertyDescription("The month it happened, for example 2026-03")
        String date) {

    Company.RedFlag toDomain() {
        YearMonth month;
        try {
            month = YearMonth.parse(Objects.requireNonNull(date, "date").strip());
        } catch (DateTimeParseException e) {
            throw new InvalidValueException(McpRefusal.RED_FLAG_MONTH.with());
        }
        return new Company.RedFlag(fact, source, month);
    }
}
