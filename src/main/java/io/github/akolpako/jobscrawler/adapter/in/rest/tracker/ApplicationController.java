package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationAnchor;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationPage;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationQuery;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationRegistration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.Registration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The user's applications. An applied vacancy records its own; the user registers the others.
 */
@RestController
@RequestMapping("/api/applications")
class ApplicationController {

    private static final int PAGE_SIZE = 50;

    private final TrackApplicationsUseCase applications;
    private final PipelineCalendar calendar;
    private final QueryCompaniesUseCase companies;

    ApplicationController(
            TrackApplicationsUseCase applications, PipelineCalendar calendar, QueryCompaniesUseCase companies) {
        this.applications = applications;
        this.calendar = calendar;
        this.companies = companies;
    }

    /**
     * A page of the applications, newest first. {@code around} or {@code aroundVacancy} asks for the page an
     * application stands on instead of {@code page}; see {@link TrackApplicationsUseCase#page}.
     */
    @GetMapping
    ApplicationPageResponse list(
            @KeysOf(ApplicationSegment.class) @RequestParam(defaultValue = "all") String segment,
            @RequestParam(required = false) @Nullable String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) @Nullable String around,
            @RequestParam(required = false) @Nullable String aroundVacancy) {
        ApplicationQuery query = new ApplicationQuery(
                ApiKeys.parse(ApplicationSegment.class, segment, "segment"),
                q,
                Requests.paging(page, PAGE_SIZE),
                anchor(around, aroundVacancy));
        ApplicationPage found = applications.page(query);
        return ApplicationPageResponse.from(
                found,
                calendar.today(),
                ShownCompanies.of(companies, found.page().items().stream().map(Application::companyId)));
    }

    /**
     * Registers an application sent outside the pipeline: 201 with the new one, or 200 with the stored one of the
     * same link, or of the same company and role sent on the same day, which stays unchanged.
     */
    @PostMapping
    ResponseEntity<ApplicationResponse> register(@RequestBody ApplicationRequest request) {
        String company = Requests.required(request.company(), "company");
        String role = Requests.required(request.role(), "role");
        List<FileRef> files = FileRequest.toDomain(request.files());
        ApplicationRegistration registration = Requests.build(
                RestRefusal.INVALID_APPLICATION,
                () -> new ApplicationRegistration(
                        company.strip(),
                        role.strip(),
                        blankToNull(request.link()),
                        request.appliedAt(),
                        request.channel(),
                        request.salary(),
                        request.notePath(),
                        files));
        Registration result = applications.register(registration);
        HttpStatus status = result.existing() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response(result.application()));
    }

    /**
     * Changes the application stored with the request's {@code version}; 409 when it changed. New paths of an
     * application of the pipeline move the preparation of its vacancy too.
     */
    @PatchMapping("/{id}")
    ApplicationResponse update(@PathVariable String id, @RequestBody ApplicationPatchRequest request) {
        long version = Requests.required(request.version(), "version");
        ApplicationUpdate update = request.toUpdate();
        try {
            return response(applications.update(id, update, version));
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }

    private static @Nullable ApplicationAnchor anchor(@Nullable String around, @Nullable String aroundVacancy) {
        if (around != null && aroundVacancy != null) {
            throw new InvalidRequestException(RestRefusal.AROUND_TWICE.with());
        }
        if (around != null) {
            return new ApplicationAnchor.ById(around);
        }
        return aroundVacancy == null ? null : new ApplicationAnchor.ByVacancy(aroundVacancy);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private ApplicationResponse response(Application application) {
        return ApplicationResponse.from(
                application, calendar.today(), ShownCompanies.of(companies, Stream.of(application.companyId())));
    }
}
