package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ClosedInPreparation;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.PipelineUseCase;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.StatsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The pipeline summary and the numbers of a period. Nothing here changes data. */
@RestController
@RequestMapping("/api")
class PipelineController {

    /** The period of the stats when the request names none: the last seven days, today included. */
    static final int DEFAULT_DAYS = 7;

    private final PipelineUseCase pipeline;
    private final StatsUseCase stats;
    private final PipelineCalendar calendar;
    private final QueryCompaniesUseCase companies;

    PipelineController(
            PipelineUseCase pipeline, StatsUseCase stats, PipelineCalendar calendar, QueryCompaniesUseCase companies) {
        this.pipeline = pipeline;
        this.stats = stats;
        this.calendar = calendar;
        this.companies = companies;
    }

    /** The five stages and what needs attention. */
    @GetMapping("/pipeline")
    PipelineResponse pipeline() {
        Pipeline summary = pipeline.pipeline();
        return PipelineResponse.from(
                summary,
                ShownCompanies.of(
                        companies,
                        summary.attention().stream()
                                .filter(ClosedInPreparation.class::isInstance)
                                .map(attention -> ((ClosedInPreparation) attention).companyId())));
    }

    /**
     * @param from first day, ISO; absent for six days before {@code to}
     * @param to   last day, ISO; absent for today
     */
    @GetMapping("/stats")
    StatsResponse stats(
            @RequestParam(required = false) @Nullable String from,
            @RequestParam(required = false) @Nullable String to) {
        LocalDate last = to == null || to.isBlank() ? today() : day(to, "to");
        LocalDate first = from == null || from.isBlank() ? last.minusDays(DEFAULT_DAYS - 1) : day(from, "from");
        if (first.isAfter(last)) {
            throw new InvalidRequestException(RestRefusal.FROM_AFTER_TO.with());
        }
        return StatsResponse.from(stats.stats(first, last));
    }

    private LocalDate today() {
        return calendar.today();
    }

    private static LocalDate day(String value, String parameter) {
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException(RestRefusal.ISO_DATE.with(parameter));
        }
    }
}
