package io.github.akolpako.jobscrawler.application.company;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingCompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CompanyRegistryTest {

    private static final CompanyNames NAMES = new CompanyNames(List.of("AG", "(Schweiz)"));

    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final CompanyRegistry registry = new CompanyRegistry(companies);

    @Test
    void resolve_unknownName_createsCompany() {
        Map<String, Company> resolved = registry.resolve(List.of("Example AG"), NAMES);

        assertThat(companies.findAll()).containsExactly(resolved.get("Example AG"));
    }

    @Test
    void resolve_nameOfAliasWithSuffix_returnsStoredCompany() {
        Company post = companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example Post")
                .withAliases("Muster Post")
                .build());

        Map<String, Company> resolved = registry.resolve(List.of("Muster Post AG"), NAMES);

        assertThat(resolved).containsExactly(Map.entry("Muster Post AG", post));
    }

    @Test
    void resolve_oldNameAfterRename_returnsRenamedCompany() {
        Company post = companies.insert(
                CompanyFixture.create().unsaved().withName("Example Post").build());
        Company renamed = companies.update(
                post.withUserFields(new CompanyEdit("Gelbe Post", List.of(), null, false, null), post.version()));

        Map<String, Company> resolved = registry.resolve(List.of("Example Post AG"), NAMES);

        assertThat(resolved).containsExactly(Map.entry("Example Post AG", renamed));
    }

    @Test
    void resolve_sameNewCompanyWrittenTwoWays_createsOne() {
        Map<String, Company> resolved = registry.resolve(List.of("Example (Schweiz) AG", "EXAMPLE"), NAMES);

        assertThat(resolved.get("EXAMPLE")).isEqualTo(resolved.get("Example (Schweiz) AG"));
        assertThat(companies.findAll()).hasSize(1);
    }

    @Test
    void resolve_twoThreadsMeetSameNewName_createOneCompany() throws Exception {
        FirstTwoLookupsWaitForEachOther repository = new FirstTwoLookupsWaitForEachOther();
        Callable<Map<String, Company>> first =
                () -> new CompanyRegistry(repository).resolve(List.of("Example AG"), NAMES);
        Callable<Map<String, Company>> second =
                () -> new CompanyRegistry(repository).resolve(List.of("Example AG"), NAMES);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        List<Future<Map<String, Company>>> results = pool.invokeAll(List.of(first, second));
        pool.close();

        assertThat(repository.findAll()).hasSize(1);
        assertThat(results.get(0).get().get("Example AG").id())
                .isEqualTo(results.get(1).get().get("Example AG").id());
    }

    @Test
    void resolve_otherInstanceCreatedNameMeanwhile_takesItsCompany() {
        Company other = companies.insert(Company.named("Example AG"));
        CompanyRepository staleFirstRead = new NoCompaniesOnFirstRead(companies);

        Map<String, Company> resolved = new CompanyRegistry(staleFirstRead).resolve(List.of("Example AG"), NAMES);

        assertThat(resolved.get("Example AG")).isEqualTo(other);
    }

    private static final class NoCompaniesOnFirstRead extends ForwardingCompanyRepository {

        private boolean read;

        NoCompaniesOnFirstRead(CompanyRepository delegate) {
            super(delegate);
        }

        @Override
        public List<Company> findAll() {
            if (!read) {
                read = true;
                return List.of();
            }
            return super.findAll();
        }
    }

    private static final class FirstTwoLookupsWaitForEachOther extends ForwardingCompanyRepository {

        private final CyclicBarrier bothLooking = new CyclicBarrier(2);
        private final AtomicInteger lookups = new AtomicInteger();

        FirstTwoLookupsWaitForEachOther() {
            super(new FakeCompanyRepository());
        }

        @Override
        public List<Company> findAll() {
            List<Company> found = super.findAll();
            if (lookups.incrementAndGet() <= 2) {
                awaitOtherLookupBriefly();
            }
            return found;
        }

        private void awaitOtherLookupBriefly() {
            try {
                bothLooking.await(300, TimeUnit.MILLISECONDS);
            } catch (TimeoutException | BrokenBarrierException otherLookupNeverCameOrAlreadyLeft) {
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
