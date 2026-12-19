package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoHint;
import io.github.akolpako.jobscrawler.application.port.in.company.LogoOutcome;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.company.HomePageReader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoDownloader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Downloads logos once per company: from the link a site showed with a posting, after a collection, once a text of
 * a vacancy of the company was taken, and from what the logo agent found, which also replaces a stored logo when
 * the agent gives another link: at most {@value #REQUESTS_PER_HINT} requests a hint, its link, the company's home
 * page, the icon the page declares, the {@code apple-touch-icon.png} and the {@code favicon.ico} of the site, in
 * this order. A link that failed for a while only is tried again at a later collection, up to three times. The
 * picture is stored before the company says it has one, so a company that says so always has it; a download is
 * never inside a retried write, so a conflict does not repeat a request.
 */
public class CompanyLogoService implements CompanyLogoUseCase {

    /** Companies a collection downloads logos for at most; the rest wait for the next one. */
    static final int PER_COLLECTION = 20;
    /** Between two downloads after a collection: the image stores are other hosts than the sources, but one host. */
    static final Duration PAUSE = Duration.ofSeconds(1);
    /** Requests for one hint of the agent at most, the home page included. */
    static final int REQUESTS_PER_HINT = 4;

    private final LogoStores stores;
    private final LogoDownloader downloader;
    private final SiteIcons sites;
    private final PipelineClock clock;
    private final Sleeper sleeper;

    public CompanyLogoService(
            LogoStores stores, LogoDownloader downloader, HomePageReader pages, PipelineClock clock, Sleeper sleeper) {
        this.stores = stores;
        this.downloader = downloader;
        this.sites = new SiteIcons(pages);
        this.clock = clock;
        this.sleeper = sleeper;
    }

    @Override
    public Optional<byte[]> logo(String companyId) {
        Company company =
                stores.companies().findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
        if (!company.logo().stored()) {
            return Optional.empty();
        }
        return stores.logos().find(companyId).map(LogoPng::bytes);
    }

    @Override
    public List<String> companiesWithLogo() {
        return stores.companies().findAll().stream()
                .filter(company -> company.logo().stored())
                .map(company -> Objects.requireNonNull(company.id(), "stored company has no id"))
                .toList();
    }

    @Override
    public LogoOutcome fromAgent(String companyId, LogoHint hint) {
        Company company =
                stores.companies().findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
        if (company.logo() instanceof CompanyLogo.Stored stored) {
            return replace(companyId, stored, hint);
        }
        String given = hint.logoUrl();
        String primary = given != null ? given : Objects.requireNonNull(hint.website());
        if (!company.logo().worthTrying(primary)) {
            return new LogoOutcome.Refused(primary + ": refused before");
        }
        LogoFailures failures = new LogoFailures();
        Optional<String> stored = fromHint(companyId, hint, failures);
        if (stored.isPresent()) {
            return new LogoOutcome.Stored(stored.get());
        }
        refuse(companyId, primary, failures);
        return new LogoOutcome.Refused(failures.reason());
    }

    /**
     * A new link replaces a stored logo, so a wrong one can be put right; the link it came from is not downloaded
     * again, and a failure keeps the stored logo without a refusal.
     */
    private LogoOutcome replace(String companyId, CompanyLogo.Stored stored, LogoHint hint) {
        if (stored.from().equals(hint.logoUrl()) || stored.from().equals(hint.website())) {
            return new LogoOutcome.AlreadyFrom(stored.from());
        }
        LogoFailures failures = new LogoFailures();
        Optional<String> replaced = fromHint(companyId, hint, failures);
        if (replaced.isPresent()) {
            return new LogoOutcome.Stored(replaced.get());
        }
        return new LogoOutcome.NotReplaced(failures.reason());
    }

    /**
     * Forgets the refusals worth another search ({@link CompanyLogo.Refused#worthAnotherSearch()}): a site alone whose
     * root had no {@code apple-touch-icon.png} before the server read home pages, a site that answered 400, 401 or
     * 403 to its home page or root icon, and a home page that declared no icon before the server tried the
     * {@code favicon.ico}. The logo agent lists those companies again. Refusals of a picture stay; a
     * second call finds none of the first.
     *
     * @return the names of the companies listed again
     */
    @Override
    public List<String> recheckSiteRefusals() {
        return stores.companies().findAll().stream()
                .filter(company ->
                        company.logo() instanceof CompanyLogo.Refused refused && refused.worthAnotherSearch())
                .filter(company -> forgetSiteRefusal(Objects.requireNonNull(company.id(), "stored company has no id")))
                .map(Company::name)
                .toList();
    }

    private boolean forgetSiteRefusal(String companyId) {
        return OptimisticRetry.call(() -> {
            Company company =
                    stores.companies().findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
            if (!(company.logo() instanceof CompanyLogo.Refused refused && refused.worthAnotherSearch())) {
                return false;
            }
            stores.companies().update(company.withLogo(CompanyLogo.NONE));
            return true;
        });
    }

    /** {@code logoUrl}, then the icons of {@code website}, within {@link #REQUESTS_PER_HINT}. */
    private Optional<String> fromHint(String companyId, LogoHint hint, LogoFailures failures) {
        int left = REQUESTS_PER_HINT;
        String logoUrl = hint.logoUrl();
        if (logoUrl != null) {
            left--;
            Optional<String> stored = tryLink(companyId, logoUrl, logoUrl, failures);
            if (stored.isPresent()) {
                return stored;
            }
        }
        String website = hint.website();
        if (website == null) {
            return Optional.empty();
        }
        List<SiteIcons.SiteIcon> links = sites.links(website, failures);
        // A list without links was given no request; any other one cost the read of the home page.
        left = links.isEmpty() ? left : left - 1;
        for (SiteIcons.SiteIcon icon : links.subList(0, Math.min(left, links.size()))) {
            Optional<String> stored = tryLink(companyId, icon.link(), icon.label(), failures);
            if (stored.isPresent()) {
                return stored;
            }
        }
        return Optional.empty();
    }

    @Override
    public void notFound(String companyId) {
        record(companyId, before -> new CompanyLogo.NotFound(clock.now()));
    }

    @Override
    public List<Company> logosToFind(int limit) {
        List<Company> companies = stores.companies().findAll();
        Map<String, String> links = LogoLinks.ofCompaniesWithout(companies, stores.vacancies());
        return companies.stream()
                .filter(company -> company.logo().toFind(links.get(company.id())))
                .limit(limit)
                .toList();
    }

    /**
     * Downloads the logos of companies that have none and a vacancy whose text was taken, from the links their
     * postings showed, one company after another with a pause, at most {@link #PER_COLLECTION}: the company a text
     * was taken of last comes first. A card without a text leads to no request. A link refused before is not tried
     * again.
     *
     * @return how many companies were tried
     * @throws InterruptedException when the thread is interrupted during a pause
     */
    public int fetchFromPostings() throws InterruptedException {
        Map<String, Company> companies = stores.companies().findAll().stream()
                .collect(Collectors.toMap(
                        company -> Objects.requireNonNull(company.id(), "stored company has no id"),
                        Function.identity()));
        Map<String, String> links = LogoLinks.ofCompaniesWithout(companies.values(), stores.vacancies());
        int tried = 0;
        for (String id : stores.vacancies().findCompaniesWithText(links.keySet())) {
            Company company = Objects.requireNonNull(companies.get(id), "company of a link");
            String link = Objects.requireNonNull(links.get(id), "link of a company");
            if (!company.logo().worthTrying(link)) {
                continue;
            }
            if (tried == PER_COLLECTION) {
                break;
            }
            if (tried > 0) {
                sleeper.sleep(PAUSE);
            }
            tried++;
            LogoFailures failures = new LogoFailures();
            if (tryLink(id, link, link, failures).isEmpty()) {
                refuse(id, link, failures);
            }
        }
        return tried;
    }

    /**
     * @param label what the failure is reported under
     * @return the link when it gave a logo, now stored; empty with its failure added otherwise
     */
    private Optional<String> tryLink(String companyId, String link, String label, LogoFailures failures) {
        LogoPng logo;
        try {
            logo = downloader.download(link);
        } catch (LogoRefusedException e) {
            failures.add(label, e);
            return Optional.empty();
        }
        stores.logos().save(companyId, logo);
        record(companyId, before -> new CompanyLogo.Stored(link, clock.now()));
        return Optional.of(link);
    }

    /** Keeps the refusal under {@code link}, counting the attempts at that link. */
    private void refuse(String companyId, String link, LogoFailures failures) {
        record(
                companyId,
                before ->
                        CompanyLogo.Refused.after(before, link, failures.reason(), failures.temporary(), clock.now()));
    }

    /** Writes what was tried; a refusal does not undo a logo another instance stored meanwhile. */
    private void record(String companyId, UnaryOperator<CompanyLogo> logo) {
        OptimisticRetry.call(() -> {
            Company company =
                    stores.companies().findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
            CompanyLogo next = logo.apply(company.logo());
            if (company.logo().stored() && !next.stored()) {
                return company;
            }
            return stores.companies().update(company.withLogo(next));
        });
    }
}
