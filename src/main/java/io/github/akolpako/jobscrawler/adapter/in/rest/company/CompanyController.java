package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ConflictException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Companies: the list with briefs, and what the user changes: aliases, block, watch and target. A block carries
 * over to the company's vacancies; a watch moves its rated ones between the bands and the watch list of the review.
 */
@RestController
@RequestMapping("/api/companies")
class CompanyController {

    /**
     * The logo agent may replace a stored logo, so the browser asks each time and gets 304 while the picture's ETag
     * still matches.
     */
    private static final CacheControl LOGO_CACHE = CacheControl.noCache().cachePrivate();

    private final QueryCompaniesUseCase query;
    private final ManageCompaniesUseCase manage;
    private final CompanyLogoUseCase logos;
    private final PipelineCalendar calendar;

    CompanyController(
            QueryCompaniesUseCase query,
            ManageCompaniesUseCase manage,
            CompanyLogoUseCase logos,
            PipelineCalendar calendar) {
        this.query = query;
        this.manage = manage;
        this.logos = logos;
        this.calendar = calendar;
    }

    /** By name, ignoring case. */
    @GetMapping
    List<CompanyResponse> list() {
        LocalDate today = calendar.today();
        return query.list().stream()
                .map(company -> CompanyResponse.from(company, today))
                .toList();
    }

    @GetMapping("/{id}")
    CompanyResponse get(@PathVariable String id) {
        return query.find(id)
                .map(company -> CompanyResponse.from(company, calendar.today()))
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_COMPANY.with(id)));
    }

    /** The ids of the companies with a logo: the UI asks only for those and shows the letters of the others. */
    @GetMapping("/logos")
    List<String> logos() {
        return logos.companiesWithLogo();
    }

    /**
     * Lists again for the logo agent the companies whose site alone was refused before the server read home pages for
     * their icon or whose site answered 400, 401 or 403; a refusal of a picture stays. Sends no request; a second call lists none.
     */
    @PostMapping("/logos/recheck")
    LogoRecheckResponse recheckLogos() {
        return LogoRecheckResponse.of(logos.recheckSiteRefusals());
    }

    /** The logo as a PNG of 128 by 128 pixels; 404 when the company has none, and the UI shows its letters. */
    @GetMapping("/{id}/logo")
    ResponseEntity<byte[]> logo(@PathVariable String id) {
        try {
            byte[] png = logos.logo(id).orElseThrow(() -> new NotFoundException(RestRefusal.NO_LOGO.with(id)));
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .cacheControl(LOGO_CACHE)
                    .eTag(eTag(png))
                    .body(png);
        } catch (UnknownCompanyException e) {
            throw new NotFoundException(e.message());
        }
    }

    private static String eTag(byte[] png) {
        try {
            return "\""
                    + HexFormat.of()
                            .formatHex(MessageDigest.getInstance("SHA-256").digest(png), 0, 16) + "\"";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }

    /** Adds a company by hand; 409 of type {@link ConflictException#NAME_TAKEN} when another goes by its name. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CompanyResponse create(@RequestBody CompanyRequest request) {
        return respond(() -> manage.create(request.toEdit()), "");
    }

    /**
     * Replaces the user's fields of the company stored with the request's {@code version}; 409 when it changed, and
     * 409 of type {@link ConflictException#NAME_TAKEN} when another company goes by one of its names.
     */
    @PutMapping("/{id}")
    CompanyResponse put(@PathVariable String id, @RequestBody CompanyRequest request) {
        long version = Requests.required(request.version(), "version");
        return respond(() -> manage.edit(id, request.toEdit(), version), id);
    }

    /**
     * Merges another record of the same company into this one: its name and aliases become aliases, its vacancies
     * and applications move here, and it is removed. Answers this company as stored.
     */
    @PostMapping("/{id}/merge")
    CompanyResponse merge(@PathVariable String id, @RequestBody CompanyMergeRequest request) {
        String other = Requests.required(request.companyId(), "companyId");
        return respond(() -> manage.merge(id, other), id);
    }

    private CompanyResponse respond(Supplier<Company> change, String id) {
        try {
            return CompanyResponse.from(change.get(), calendar.today());
        } catch (UnknownCompanyException e) {
            throw new NotFoundException(e.message());
        } catch (DuplicateCompanyException e) {
            throw new ConflictException(e.message(), ConflictException.NAME_TAKEN);
        }
    }
}
